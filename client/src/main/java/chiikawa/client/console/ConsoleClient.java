package chiikawa.client.console;

import chiikawa.client.RoomView;
import chiikawa.client.BattleView;
import chiikawa.client.ServerConnection;
import chiikawa.common.model.Character;
import chiikawa.common.model.CardKind;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageFormatException;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/** 키보드와 서버 알림을 한 화면 스레드에서 처리하는 확인용 콘솔. */
public final class ConsoleClient {
    private sealed interface Event {}
    private record Input(String line) implements Event {}
    private record Received(Message message) implements Event {}
    private record Disconnected() implements Event {}
    private enum Stage { NICKNAME, WAITING, JOINED, RETRY }

    private final BufferedReader input;
    private final PrintWriter output;
    private final LinkedBlockingQueue<Event> events = new LinkedBlockingQueue<>();
    private final Deque<Event> pendingInput = new ArrayDeque<>();
    private final RoomView view = new RoomView();
    private final BattleView battle = new BattleView();
    private ServerConnection connection;
    private Stage stage;
    private boolean gameStarted;
    private volatile boolean running;

    public ConsoleClient(Reader input, PrintWriter output) {
        this.input = input instanceof BufferedReader buffered ? buffered : new BufferedReader(input);
        this.output = output;
    }

    public void run(String host, int port) throws InterruptedException {
        running = true;
        Thread keyboard = new Thread(this::readKeyboard, "console-keyboard");
        keyboard.setDaemon(true);
        keyboard.start();
        try {
            connect(host, port);
            while (running) {
                Event event;
                if (stage != Stage.WAITING && !pendingInput.isEmpty()) {
                    event = pendingInput.removeFirst();
                } else if (stage == Stage.WAITING) {
                    event = events.poll(2, TimeUnit.SECONDS);
                    if (event == null) {
                        output.println("서버 응답을 기다리는 시간이 초과되었습니다");
                        break;
                    }
                } else {
                    event = events.take();
                }
                if (event instanceof Input line) {
                    if (stage == Stage.WAITING) {
                        pendingInput.addLast(line);
                    } else {
                        handleInput(line.line(), host, port);
                    }
                } else if (event instanceof Received received) {
                    handleMessage(received.message());
                } else {
                    output.println("서버와 연결이 끊겼습니다");
                    running = false;
                }
            }
        } catch (IOException exception) {
            output.println("서버와 연결이 끊겼습니다");
        } finally {
            running = false;
            if (connection != null) { connection.close(); }
            keyboard.interrupt();
            output.flush();
        }
    }

    private void connect(String host, int port) {
        connection = new ServerConnection();
        connection.setMessageListener(message -> events.add(new Received(message)));
        connection.setDisconnectListener(() -> events.add(new Disconnected()));
        try {
            connection.connect(host, port);
            stage = Stage.NICKNAME;
            promptNickname();
        } catch (IOException | IllegalArgumentException exception) {
            connection.close();
            stage = Stage.RETRY;
            output.println("서버에 연결할 수 없습니다");
            output.println("다시 시도하시겠습니까? (y/n)");
        }
    }

    private void readKeyboard() {
        try {
            while (running) {
                String line = input.readLine();
                if (!running) { return; }
                events.add(new Input(line));
                if (line == null) { return; }
            }
        } catch (IOException exception) {
            if (running) { events.add(new Input(null)); }
        }
    }

    private void handleInput(String line, String host, int port) throws IOException {
        if (line == null) {
            if (stage == Stage.JOINED) { connection.send(Message.leave()); }
            running = false;
            return;
        }
        if (stage == Stage.RETRY) {
            if (line.trim().equalsIgnoreCase("y")) { connect(host, port); }
            else { running = false; }
        } else if (stage == Stage.NICKNAME) {
            var nickname = Protocol.normalizeNickname(line);
            if (nickname.isEmpty()) {
                output.println("닉네임은 1~12자의 한글·영문·숫자·_만 쓸 수 있습니다");
                promptNickname();
            } else {
                stage = Stage.WAITING;
                connection.send(Message.hello(nickname.get()));
            }
        } else {
            String normalized = line.trim().toLowerCase(java.util.Locale.ROOT);
            if ((gameStarted || view.phase().equals("IN_GAME"))
                    && !normalized.equals("leave")) {
                if (!battle.result().equals("ONGOING")) {
                    output.println("전투가 끝났습니다. leave로 나갈 수 있습니다");
                    output.flush();
                    return;
                }
                String[] command = line.trim().split("\\s+");
                if (command[0].equalsIgnoreCase("play")) {
                    if (command.length < 2 || command.length > 3) {
                        output.println("사용법: play <번호> [닉네임]");
                    } else {
                        try {
                            connection.send(command.length == 2 ? Message.play(command[1])
                                    : Message.play(command[1], command[2]));
                        } catch (MessageFormatException exception) {
                            output.println("메시지 형식이 올바르지 않습니다");
                        }
                    }
                    output.flush();
                    return;
                }
                switch (normalized) {
                    case "end" -> connection.send(Message.endTurn());
                    case "status" -> printBattleState();
                    case "hand" -> printHand();
                    case "help" -> printBattleHelp();
                    default -> output.println("전투 명령: hand / play <번호> [닉네임] / end / status / help / leave");
                }
                output.flush();
                return;
            }
            String[] command = line.trim().split("\\s+");
            if (command[0].equalsIgnoreCase("select")) {
                if (command.length != 2 || Character.fromName(command[1]).isEmpty()) {
                    output.println("사용법: select <chiikawa|hachiware|usagi>");
                } else {
                    // 중복 선택 여부는 서버가 결정한다. 응답 전에는 화면 상태를 바꾸지 않는다.
                    connection.send(Message.select(Character.fromName(command[1]).orElseThrow()));
                }
                return;
            }
            switch (line.trim().toLowerCase(java.util.Locale.ROOT)) {
                case "ready" -> connection.send(Message.ready());
                case "unready" -> connection.send(Message.unready());
                case "leave" -> {
                    connection.send(Message.leave());
                    running = false;
                    output.println("방에서 나갔습니다");
                }
                case "help" -> output.println("명령: select <chiikawa|hachiware|usagi> (캐릭터 선택), "
                        + "ready (준비 완료), unready (준비 취소), help (도움말), leave (나가기)");
                default -> output.println("알 수 없는 명령입니다. help를 입력하세요");
            }
        }
    }

    private void handleMessage(Message message) {
        switch (message.type()) {
            case WELCOME -> {
                view.accept(message);
                battle.accept(message);
                output.println("입장 완료: " + view.nickname());
                // WELCOME 다음의 전체 상태를 받은 뒤 대기 중인 키보드 입력을 처리한다.
            }
            case ROOM_STATE -> {
                view.accept(message);
                stage = Stage.JOINED;
                output.println("참가자 목록 (" + view.players().size() + "/3)");
                int order = 1;
                for (PlayerEntry player : view.players()) {
                    String character = player.character() == null ? "미선택" : player.character().displayName();
                    output.println("P" + order++ + " " + player.nickname() + " [" + character + "] "
                            + (player.ready() ? "준비완료" : "준비안됨"));
                }
                if (!gameStarted && !view.phase().equals("IN_GAME")) {
                    for (Character character : Character.values()) {
                        String selectedBy = view.players().stream()
                                .filter(player -> player.character() == character)
                                .map(PlayerEntry::nickname).findFirst().orElse(null);
                        output.println(character.displayName() + " (" + character.role() + ") - "
                                + (selectedBy == null ? "선택 가능" : selectedBy + " 선택"));
                    }
                }
                if (gameStarted || view.phase().equals("IN_GAME")) {
                    if (battle.round() == 0) {
                        output.println("전투 상태를 기다리고 있습니다. status로 확인하거나 leave로 나갈 수 있습니다");
                    }
                } else {
                    output.println("명령 안내: select <chiikawa|hachiware|usagi> / ready / unready / help / leave");
                }
            }
            case GAME_START -> {
                gameStarted = true;
                stage = Stage.JOINED;
                output.println("게임 시작!");
                int order = 1;
                for (PlayerEntry player : PlayerEntry.decodeList(message.field(Message.PLAYERS).orElseThrow())) {
                    output.println("P" + order++ + " " + player.nickname() + " - " + player.character().displayName());
                }
                output.println("전투 상태를 기다리고 있습니다. status로 확인하거나 leave로 나갈 수 있습니다");
            }
            case BATTLE_STATE -> {
                boolean wasMyTurn = battle.isMyTurn();
                int previousRound = battle.round();
                battle.accept(message);
                gameStarted = true;
                stage = Stage.JOINED;
                printBattleState();
                if (battle.isMyTurn() && (!wasMyTurn || previousRound != battle.round())) {
                    printHand();
                }
            }
            case HAND -> battle.accept(message);
            case BATTLE_END -> {
                battle.accept(message);
                output.println(battle.result().equals("VICTORY") ? "승리!" : "패배…");
                printBattleState();
            }
            case BATTLE_LOG -> {
                battle.accept(message);
                if (message.field(Message.ACTION).orElse("").equals("TIMEOUT")) {
                    output.println("[시간 초과] " + message.field(Message.ACTOR).orElse(""));
                } else {
                    printBattleLog(message);
                }
            }
            case REJECT -> {
                output.println(message.field(Message.MESSAGE).orElse("요청이 거절되었습니다"));
                String code = message.field(Message.CODE).orElse("");
                if (message.field(Message.REQUEST).orElse("").equals("HELLO")) {
                    switch (code) {
                        case "NICKNAME_INVALID", "NICKNAME_TAKEN" -> {
                            stage = Stage.NICKNAME;
                            promptNickname();
                        }
                        case "ROOM_FULL", "GAME_IN_PROGRESS", "VERSION_MISMATCH" -> running = false;
                        default -> {
                            stage = Stage.NICKNAME;
                            promptNickname();
                        }
                    }
                }
            }
            default -> { /* 화면 처리 대상이 아닌 메시지는 무시한다. */ }
        }
        output.flush();
    }

    private void promptNickname() {
        output.println("닉네임을 입력하세요 (1~12자)");
        output.flush();
    }

    private void printBattleState() {
        if (battle.round() == 0) {
            output.println("전투 상태를 기다리고 있습니다");
            return;
        }
        long timeLeftMs = battle.timeLeftMs();
        long seconds = timeLeftMs / 1000 + (timeLeftMs % 1000 == 0 ? 0 : 1);
        boolean ongoing = battle.result().equals("ONGOING");
        output.println("라운드 " + battle.round() + (ongoing ? " | 차례: " + battle.turn()
                + " (남은 시간 " + seconds + "초)" : " | 전투 종료"));
        var monster = battle.monster();
        output.println(monster.name() + " HP " + monster.hp() + "/" + monster.maxHp()
                + " 보호막 " + monster.shield() + " | 다음 행동: " + monster.intent().displayName()
                + " (" + monster.intent().description() + ")");
        int order = 1;
        for (var player : battle.players()) {
            String state = switch (player.state()) {
                case "DOWN" -> " | 쓰러짐";
                case "LEFT" -> " | 연결 끊김(쓰러짐)";
                default -> "";
            };
            output.println("P" + order++ + " " + player.nickname() + " [" + player.character().displayName()
                    + "] HP " + player.hp() + "/" + player.maxHp() + " 보호막 " + player.shield()
                    + " 기력 " + player.energy() + " 손패 " + player.handSize() + state);
        }
        output.println(ongoing ? "명령 안내: hand / play <번호> [닉네임] / end / status / help / leave"
                : "명령 안내: leave (나가기)");
    }

    private void printBattleHelp() {
        output.println("명령: hand (손패), play <번호> [닉네임] (카드 사용), "
                + "end (턴 종료), status (전투 상태), help (도움말), leave (나가기)");
    }

    private void printHand() {
        output.println("내 손패:");
        if (battle.hand().isEmpty()) {
            output.println("손패가 비어 있습니다");
        }
        for (var card : battle.hand()) {
            output.println(card.id() + " " + card.kind().displayName() + " (기력 "
                    + card.kind().cost() + ") - " + card.kind().description());
        }
    }

    private void printBattleLog(Message message) {
        String actor = displayTarget(message.field(Message.ACTOR).orElseThrow());
        String action = message.field(Message.ACTION).orElseThrow();
        String actionName;
        try { actionName = CardKind.valueOf(action).displayName(); }
        catch (IllegalArgumentException cardUnknown) {
            try { actionName = MonsterAction.valueOf(action).displayName(); }
            catch (IllegalArgumentException monsterUnknown) {
                actionName = switch (action) {
                    case "DOWN" -> "쓰러짐";
                    case "LEFT" -> "연결 끊김(쓰러짐)";
                    default -> action;
                };
            }
        }
        StringBuilder effects = new StringBuilder();
        BattleEntries.EffectEntry previous = null;
        for (var effect : BattleEntries.EffectEntry.decodeList(message.field(Message.EFFECTS).orElseThrow())) {
            if (previous != null && previous.target().equals(effect.target()) && previous.kind().equals(effect.kind())) {
                effects.append(", ").append(effect.amount());
            } else {
                if (!effects.isEmpty()) { effects.append(", "); }
                String kind = switch (effect.kind()) {
                    case "DAMAGE" -> "피해";
                    case "BLOCKED" -> "보호막 흡수";
                    case "SHIELD" -> "보호막";
                    case "HEAL" -> "회복";
                    case "BUFF" -> "강화";
                    case "ENERGY" -> "기력";
                    case "LOSE_HP" -> "HP 감소";
                    default -> effect.kind();
                };
                effects.append(displayTarget(effect.target())).append(" ").append(kind).append(" ").append(effect.amount());
            }
            previous = effect;
        }
        output.println(actor + ": " + actionName + (effects.isEmpty() ? "" : " → " + effects));
    }

    private String displayTarget(String target) {
        return target.equals(BattleEntries.MONSTER_TARGET)
                ? battle.monster() == null ? "몬스터" : battle.monster().name()
                : target;
    }
}
