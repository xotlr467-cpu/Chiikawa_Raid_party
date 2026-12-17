package chiikawa.client.console;
import chiikawa.common.protocol.ShopActions;
import chiikawa.common.model.RunRegion;

import chiikawa.client.CardLabels;
import chiikawa.client.RoomView;
import chiikawa.client.BattleView;
import chiikawa.client.BattleLogText;
import chiikawa.client.RunLogText;
import chiikawa.client.RunView;
import chiikawa.client.ServerConnection;
import chiikawa.common.model.Character;
import chiikawa.common.model.Difficulty;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.ChatRules;
import chiikawa.common.protocol.MessageFormatException;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.HeartbeatSettings;
import chiikawa.common.protocol.RunEntries.ChoiceKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.MapNode;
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
    private BattleView battle = new BattleView();
    private RunView run = new RunView();
    private ServerConnection connection;
    private Stage stage;
    private boolean gameStarted;
    /** 012: 방장이 start를 입력해 확인 답(y/n)을 기다린다. 그사이 조건이 깨지면 취소한다. */
    private boolean confirmingStart;
    /** 첫 투표 때 한 번만 지도를 저절로 보인다. 그 뒤로는 map 명령으로 본다. */
    private boolean mapShown;
    private volatile boolean running;
    private final HeartbeatSettings heartbeat;

    public ConsoleClient(Reader input, PrintWriter output) {
        this(input, output, HeartbeatSettings.DEFAULT);
    }

    public ConsoleClient(Reader input, PrintWriter output, HeartbeatSettings heartbeat) {
        this.input = input instanceof BufferedReader buffered ? buffered : new BufferedReader(input);
        this.output = output;
        this.heartbeat = heartbeat;
    }

    public void run(String host, int port) throws InterruptedException {
        output.println("다른 컴퓨터의 서버면 서버 창에 보이는 주소를 넣으세요.");
        output.println("실행: run-client.bat <주소> <포트> (예: run-client.bat 192.168.0.10 5001)");
        output.println("macOS: ./run-client.command <주소> <포트>");
        output.println("이 컴퓨터의 서버는 localhost입니다. 접속 시도: " + host + ":" + port);
        output.flush();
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
        connection = new ServerConnection(heartbeat);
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
        } else if (confirmingStart) {
            answerStart(line);
        } else {
            // 결과 화면과 다른 사람 차례에서도 채팅은 허용한다.
            String[] chatCommand = line.strip().split("\\s+", 2);
            if (chatCommand[0].equalsIgnoreCase("say")) {
                if (chatCommand.length < 2) {
                    output.println("사용법: say <내용>");
                } else {
                    var invalid = ChatRules.validate(chatCommand[1]);
                    if (invalid != null) output.println(invalid.defaultMessage());
                    else connection.send(Message.chat(ChatRules.normalize(chatCommand[1])));
                }
                output.flush();
                return;
            }
            String normalized = line.trim().toLowerCase(java.util.Locale.ROOT);
            if (normalized.equals("ping")) {
                var rtt = connection.lastRttMs();
                output.println(rtt.isPresent() ? "응답 " + rtt.getAsLong() + "ms" : "응답 측정 중");
                output.flush();
                return;
            }
            if (normalized.equals("stats")) {
                if (run.isOver()) printStats();
                else output.println("판이 끝난 뒤 통계를 볼 수 있습니다");
                output.flush();
                return;
            }
            if (normalized.equals("again")) {
                if (run.isOver()) connection.send(Message.rematch());
                else output.println("경기가 끝난 뒤 다시 할 수 있습니다");
                output.flush();
                return;
            }
            if ((gameStarted || view.phase().equals("IN_GAME"))
                    && !normalized.equals("leave")) {
                if (run.isOver()) {
                    if (normalized.equals("help")) {
                        output.println("결과 명령: ping (응답 속도) / stats (통계 다시 보기) / again (다시 하기) / say <내용> / leave");
                        output.flush();
                        return;
                    }
                    output.println("판이 끝났습니다. say <내용>으로 대화하거나 leave로 나갈 수 있습니다");
                    output.println("stats로 통계 다시 보기 / again으로 다시 하기 요청");
                    output.flush();
                    return;
                }
                String[] command = line.trim().split("\\s+");
                if (command[0].equalsIgnoreCase("vote")) {
                    if (command.length != 2) {
                        output.println("사용법: vote <칸> (예: vote 1-2)");
                    } else {
                        try {
                            // 갈 수 있는 칸인지는 서버가 정한다.
                            connection.send(Message.vote(command[1]));
                        } catch (MessageFormatException exception) {
                            output.println("메시지 형식이 올바르지 않습니다");
                        }
                    }
                    output.flush();
                    return;
                }
                if (command[0].equalsIgnoreCase("pick")) {
                    pick(command);
                    output.flush();
                    return;
                }
                if (command[0].equalsIgnoreCase("play")) {
                    if (command.length < 2 || command.length > 3) {
                        output.println("사용법: play <번호> [닉네임]");
                    } else {
                        try {
                            // play 7·play 7번은 c7로 바꿔 보낸다. c7·RESCUE 같은 입력은 그대로 보낸다.
                            String card = cardId(command[1]);
                            connection.send(command.length == 2 ? Message.play(card)
                                    : Message.play(card, command[2]));
                        } catch (MessageFormatException exception) {
                            output.println("메시지 형식이 올바르지 않습니다");
                        }
                    }
                    output.flush();
                    return;
                }
                switch (normalized) {
                    case "end" -> connection.send(Message.endTurn());
                    case "status" -> {
                        if (run.phase().map(RunPhase::isVoting).orElse(false)) {
                            printVote();
                        } else {
                            printBattleState();
                        }
                    }
                    case "map" -> printMap();
                    case "deck" -> {
                        var cards = run.deck();
                        output.println(cards.isEmpty() ? "보상이나 강화 단계부터 내 덱을 확인할 수 있습니다"
                                : "내 덱 · " + cards.size() + "장"
                                        + run.gold().map(gold -> " · 내 골드 " + gold).orElse(""));
                        if (run.choiceKind().orElse(null) == ChoiceKind.SHOP) {
                            cards.forEach(card -> output.println(label(card.id()) + " " + card.card().displayName()));
                        } else {
                            chiikawa.client.DeckText.rows(cards).forEach(output::println);
                        }
                    }
                    case "hand" -> printHand();
                    case "help" -> printBattleHelp();
                    default -> output.println("게임 명령: map / vote <칸> / pick <번호|skip> / hand"
                            + " / deck / play <번호> [닉네임] / end / status / help / leave");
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
            if (command[0].equalsIgnoreCase("difficulty")) {
                changeDifficulty(command);
                output.flush();
                return;
            }
            switch (line.trim().toLowerCase(java.util.Locale.ROOT)) {
                case "ready" -> connection.send(Message.ready());
                case "unready" -> connection.send(Message.unready());
                case "start" -> askStart();
                case "leave" -> {
                    connection.send(Message.leave());
                    running = false;
                    output.println("방에서 나갔습니다");
                }
                case "help" -> output.println("명령: select <chiikawa|hachiware|usagi> (캐릭터 선택), "
                        + "ready (준비 완료), unready (준비 취소), start (방장만: 모두 준비하면 게임 시작), "
                        + "difficulty <easy|normal|hard|extreme> (방장만: 난이도), "
                        + "ping (응답 속도), say <내용> (채팅), help (도움말), leave (나가기)");
                default -> output.println("알 수 없는 명령입니다. help를 입력하세요");
            }
        }
    }

    /** 019: 방장만 로비에서 난이도를 바꾼다. 바뀐 값은 서버의 ROOM_STATE로 모두에게 보인다. */
    private void changeDifficulty(String[] command) throws IOException {
        var difficulty = command.length == 2 ? Difficulty.fromName(command[1]) : java.util.Optional.<Difficulty>empty();
        if (difficulty.isEmpty()) {
            output.println("사용법: difficulty <easy|normal|hard|extreme> (지금: " + view.difficulty().displayName() + ")");
        } else if (!view.isLeader()) {
            output.println("방장만 난이도를 바꿀 수 있습니다 (방장: " + view.leader() + ")");
        } else {
            connection.send(Message.difficulty(difficulty.get()));
        }
    }

    static String difficultyLine(Difficulty difficulty) {
        return "난이도: " + difficulty.displayName() + " (적 최대 HP " + difficulty.hpPercent() + "%)";
    }

    /** 012: 방장이고 모두 준비했을 때만 확인을 묻는다. 실제 시작 여부는 서버가 다시 검사한다. */
    private void askStart() {
        if (!view.isLeader()) {
            output.println("방장만 게임을 시작할 수 있습니다 (방장: " + view.leader() + ")");
        } else if (!view.canStart()) {
            output.println("모든 참가자가 캐릭터를 고르고 준비해야 시작할 수 있습니다");
        } else {
            confirmingStart = true;
            output.println("게임을 시작하시겠습니까? 예: y / 아니요: n (그냥 Enter는 아니요)");
        }
        output.flush();
    }

    /** y·yes·예만 시작이다. 그 밖의 답(빈 줄 포함)은 아무것도 보내지 않는다. */
    private void answerStart(String line) throws IOException {
        confirmingStart = false;
        String answer = line.strip().toLowerCase(java.util.Locale.ROOT);
        if (!answer.equals("y") && !answer.equals("yes") && !answer.equals("예")) {
            output.println("시작을 취소했습니다");
        } else if (!view.canStart()) {
            output.println("시작 조건이 바뀌어 시작하지 않았습니다");
        } else {
            connection.send(Message.start());
        }
        output.flush();
    }

    private void printStats() {
        run.stats().ifPresentOrElse(stats -> chiikawa.client.ResultStatsText.lines(stats).forEach(output::println),
                () -> output.println("통계를 기다리고 있습니다"));
    }

    private void handleMessage(Message message) {
        switch (message.type()) {
            case CHAT_MESSAGE -> output.println("[" + message.field(Message.NICKNAME).orElse("") + "] "
                    + message.field(Message.TEXT).orElse(""));
            case WELCOME -> {
                view.accept(message);
                battle.accept(message);
                output.println("입장 완료: " + view.nickname());
                // WELCOME 다음의 전체 상태를 받은 뒤 대기 중인 키보드 입력을 처리한다.
            }
            case ROOM_STATE -> {
                view.accept(message);
                if (run.isOver() && view.phase().equals("WAITING")) {
                    battle = new BattleView();
                    battle.accept(Message.welcome(view.nickname()));
                    run = new RunView();
                    gameStarted = false;
                    mapShown = false;
                    output.println("로비로 돌아왔습니다. 캐릭터는 유지되고 준비가 취소됐습니다");
                }
                stage = Stage.JOINED;
                output.println("참가자 목록 (" + view.players().size() + "/3)");
                int order = 1;
                for (PlayerEntry player : view.players()) {
                    String character = player.character() == null ? "미선택" : player.character().displayName();
                    output.println("P" + order++ + " " + player.nickname()
                            + (player.nickname().equals(view.leader()) ? " (방장)" : "") + " [" + character + "] "
                            + (player.ready() ? "준비완료" : "준비안됨"));
                }
                if (confirmingStart && !view.canStart()) {
                    confirmingStart = false;
                    output.println("시작 조건이 바뀌어 시작 확인을 취소했습니다");
                }
                if (!gameStarted && !view.phase().equals("IN_GAME")) {
                    output.println(difficultyLine(view.difficulty()));
                    for (Character character : Character.values()) {
                        String selectedBy = view.players().stream()
                                .filter(player -> player.character() == character)
                                .map(PlayerEntry::nickname).findFirst().orElse(null);
                        output.println(character.displayName() + " (" + character.role() + ") - "
                                + (selectedBy == null ? "선택 가능" : selectedBy + " 선택"));
                    }
                }
                if (gameStarted || view.phase().equals("IN_GAME")) {
                    if (battle.round() == 0 && run.phase().isEmpty()) {
                        output.println("지도를 기다리고 있습니다. leave로 나갈 수 있습니다");
                    }
                } else {
                    boolean allReady = view.players().stream().allMatch(PlayerEntry::ready);
                    if (view.canStart()) {
                        output.println("모두 준비했습니다. start로 게임을 시작하세요");
                    } else if (allReady) {
                        output.println("방장(" + view.leader() + ")이 시작하기를 기다리고 있습니다");
                    }
                    output.println("명령 안내: select <chiikawa|hachiware|usagi> / ready / unready"
                            + (view.isLeader() ? " / start / difficulty <easy|normal|hard|extreme>" : "")
                            + " / say <내용> / help / leave");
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
                output.println("지도를 기다리고 있습니다. leave로 나갈 수 있습니다");
            }
            case RUN_MAP -> {
                run.accept(message);
                output.println("지도를 받았습니다. 10층 최종보스까지 함께 갑니다 (map으로 다시 볼 수 있습니다)");
            }
            case RUN_STATS -> run.accept(message);
            case REMATCH_STATE -> output.println("다시 하기 대기: "
                    + String.join(", ", chiikawa.common.protocol.RunEntries.decodeIds(message.field(Message.WAITING).orElseThrow())));
            case RUN_STATE -> {
                run.accept(message);
                gameStarted = true;
                stage = Stage.JOINED;
                switch (run.phase().orElseThrow()) {
                    case VOTE -> {
                        if (!mapShown) {
                            mapShown = true;
                            printMap();
                        }
                        printVote();
                    }
                    case EVENT -> printVote();
                    case REWARD, UPGRADE, REMOVE, SHOP -> printWaiting();
                    case VICTORY -> {
                        output.println("최종 승리! 아노코를 쓰러뜨렸습니다");
                        printRunSummary();
                        printStats();
                        output.println("again으로 다시 하기 / leave로 나가기");
                    }
                    case DEFEAT -> {
                        output.println("패배… " + run.floor() + "층에서 모두 쓰러졌습니다");
                        printRunSummary();
                        printStats();
                        output.println("again으로 다시 하기 / leave로 나가기");
                    }
                    default -> { /* 전투 상태는 BATTLE_STATE로 보인다. */ }
                }
            }
            case RUN_LOG -> {
                if (message.field(Message.EVENT).orElse("").equals("MOVE")
                        && java.util.Set.of("BATTLE", "MID_BOSS", "FINAL_BOSS").contains(message.field(Message.VALUE).orElse(""))) {
                    String nickname = battle.nickname();
                    battle = new BattleView();
                    if (nickname != null) battle.accept(Message.welcome(nickname));
                }
                run.accept(message);
                output.println(RunLogText.format(message));
            }
            case CHOICES -> {
                run.accept(message);
                printChoices();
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
            case DECK -> run.accept(message);
            case BATTLE_END -> {
                // 004: 전투 하나의 끝이다. 판의 끝은 RUN_STATE로 안다.
                battle.accept(message);
                output.println(battle.result().equals("VICTORY") ? "전투 승리!" : "전투 패배…");
            }
            case BATTLE_LOG -> {
                battle.accept(message);
                output.println(BattleLogText.format(message, battle.monster() == null ? null : battle.monster().name()));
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
        var here = run.mapNode(run.node());
        if (here.isPresent()) {
            output.println("[" + run.floor() + "층 · " + here.get().kind().displayName() + "] "
                    + battle.monster().name());
        }
        output.println("라운드 " + battle.round() + (ongoing ? " | 차례: " + battle.turn()
                + " (남은 시간 " + seconds + "초)" : " | 전투 종료"));
        var monster = battle.monster();
        output.println(monster.name() + (battle.bossPhase() == 2 ? " · 2페이즈" : "")
                + " HP " + monster.hp() + "/" + monster.maxHp()
                + " 보호막 " + monster.shield() + " | 다음 행동: " + monster.intent().displayName()
                + " (" + monster.intent().description() + ")"
                + (ongoing && !battle.intentTarget().isEmpty() ? " 대상 " + battle.intentTarget() : ""));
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
        if (battle.rescueAvailable()) output.println("동료 부활 (팀 1회, 기력 2) · play RESCUE <닉네임>");
        output.println(ongoing ? "명령 안내: hand / play <번호> [닉네임] / end / status / map / help / leave"
                : "명령 안내: ping (응답 속도), say <내용> (채팅) / leave (나가기)");
    }

    private void printBattleHelp() {
        output.println("명령: map (지도), vote <칸> (갈 칸 투표), pick <번호|skip> (보상·강화 고르기), "
                + "hand (손패), play <번호> [닉네임] (카드 사용), "
                + "end (턴 종료), status (지금 상태), ping (응답 속도), say <내용> (채팅), help (도움말), leave (나가기)");
    }

    /** 지도를 위층부터 글자로 보인다. 표시는 서버가 보낸 위치·지나온 칸·고를 칸 그대로이다. */
    private void printMap() {
        if (run.nodes().isEmpty()) {
            output.println("지도를 기다리고 있습니다");
            return;
        }
        output.println("지도 (* 지금 위치, v 지나옴, > 고를 수 있음)");
        for (int floor = run.nodes().stream().mapToInt(n -> n.floor()).max().orElse(0); floor >= 1; floor--) {
            StringBuilder row = new StringBuilder(floor + "층 " + RunRegion.at(floor).title() + " ");
            for (MapNode node : run.nodes()) {
                if (node.floor() != floor) {
                    continue;
                }
                String mark = node.id().equals(run.node()) ? "*"
                        : run.path().contains(node.id()) ? "v"
                        : run.options().contains(node.id()) ? ">" : " ";
                row.append(" ").append(mark).append(node.id()).append(" ").append(RunLogText.node(node));
            }
            output.println(row);
        }
        output.println("시작 " + (run.node().equals(Message.START) ? "*" : "v"));
        StringBuilder roads = new StringBuilder("길:");
        run.edges().forEach(edge -> roads.append(" ").append(edge.from()).append("→").append(edge.to()));
        output.println(roads);
        // 018: 서버가 알려 준 내 잔액. 받은 적이 없으면(예전 서버) 보이지 않는다.
        run.gold().ifPresent(gold -> output.println("내 골드 " + gold));
    }

    private void printVote() {
        long timeLeftMs = run.timeLeftMs();
        long seconds = timeLeftMs / 1000 + (timeLeftMs % 1000 == 0 ? 0 : 1);
        boolean event = run.phase().orElse(null) == RunPhase.EVENT;
        output.println((event ? run.teamVoteKind().title() : "갈 칸을 고르세요") + " (남은 시간 " + seconds + "초)");
        for (String option : run.options()) {
            String voters = String.join(", ", run.votes().stream()
                    .filter(vote -> vote.node().equals(option)).map(vote -> vote.nickname()).toList());
            String name;
            if (event) {
                var offer = chiikawa.common.model.TeamOffer.valueOf(option);
                name = offer.title() + " · " + offer.descriptionWith(run.relic().orElse(null));
            } else {
                name = run.mapNode(option).map(RunLogText::node).orElse("");
            }
            output.println("  " + option + " " + name + (voters.isEmpty() ? "" : " ← " + voters));
        }
        if (!run.options().isEmpty()) {
            output.println("명령 안내: vote <" + (event ? "선택지" : "칸")
                    + "> (예: vote " + run.options().getFirst() + ") / map / leave");
        }
    }

    /** 화면용 카드번호(c7 → 7번). 통신에는 언제나 원래 id를 쓴다. */
    private static String label(String id) {
        return CardLabels.number(id);
    }

    /** 카드번호 입력(7·7번)을 서버 id(c7)로 바꾼다. 그 밖의 입력(c7·RESCUE 등)은 그대로 둔다. */
    static String cardId(String token) {
        String digits = token.endsWith("번") ? token.substring(0, token.length() - 1) : token;
        return digits.matches("[0-9]+") ? "c" + digits : token;
    }

    /**
     * pick 1~3은 받은 후보의 순서(선택번호)이다. 카드번호는 pick 7번·pick c7처럼 쓴다.
     * 상점 제거는 pick remove 7·7번·c7 모두 카드번호이다. 고를 수 있는지는 서버가 정한다.
     */
    private void pick(String[] command) throws IOException {
        boolean shop = run.choiceKind().orElse(null) == ChoiceKind.SHOP;
        if (shop && command.length == 3 && command[1].equalsIgnoreCase("remove")) {
            String wanted = cardId(command[2]);
            var card = run.deck().stream().filter(entry -> entry.id().equals(wanted)).findFirst();
            if (card.isEmpty()) output.println("덱에 있는 카드 번호를 입력하세요");
            else connection.send(Message.choose(ShopActions.remove(card.get().id())));
            return;
        }
        if (command.length != 2) {
            output.println("사용법: pick <번호|skip> (예: pick 1)");
            return;
        }
        String choice = command[1];
        String option;
        if (choice.equalsIgnoreCase("skip")) {
            option = Message.SKIP;
        } else if (choice.matches("[0-9]+번")) {
            option = cardId(choice); // 카드번호: 선택번호와 섞이지 않게 "번"을 붙여야 한다.
        } else if (choice.matches("[0-9]+")) {
            int index;
            try { index = Integer.parseInt(choice); }
            catch (NumberFormatException exception) { index = -1; }
            if (index < 1 || index > run.choices().size()) {
                output.println(run.choices().isEmpty() ? "지금은 고를 것이 없습니다"
                        : "1~" + run.choices().size() + " 중에서 고르거나 skip을 입력하세요");
                return;
            }
            option = run.choices().get(index - 1).id();
        } else {
            option = shop ? switch (choice.toLowerCase(java.util.Locale.ROOT)) {
                case "heal" -> ShopActions.HEAL;
                case "refresh" -> ShopActions.REFRESH;
                case "relic" -> ShopActions.RELIC;
                default -> choice;
            } : choice;
        }
        try {
            connection.send(Message.choose(option));
        } catch (MessageFormatException exception) {
            output.println("메시지 형식이 올바르지 않습니다");
        }
    }

    private void printChoices() {
        var kind = run.choiceKind().orElse(ChoiceKind.REWARD);
        if (run.choices().isEmpty()) {
            output.println(switch (kind) {
                case REWARD -> "고를 보상이 없습니다. pick skip으로 넘어가세요";
                case UPGRADE -> "강화할 카드가 없습니다. pick skip으로 넘어가세요";
                case REMOVE -> "제거할 카드가 없습니다. pick skip으로 넘어가세요";
                case SHOP -> "살 카드가 없습니다. pick skip으로 그냥 지나가세요";
            });
            return;
        }
        output.println(switch (kind) {
            case REWARD -> "보상 카드를 한 장 고르세요 (덱에 더해집니다)";
            case UPGRADE -> "강화할 카드를 한 장 고르세요";
            case REMOVE -> "덱에서 제거할 카드를 한 장 고르세요";
            case SHOP -> "상점 · 상품 하나를 사거나 pick skip으로 무료로 지나가세요"
                    + run.gold().map(gold -> " (내 골드 " + gold + ")").orElse("");
        });
        if (kind == ChoiceKind.SHOP) {
            if (!run.shopRefreshed()) output.println("pick refresh · 카드 새로고침 1회 " + ShopActions.REFRESH_PRICE + "골드 (구매 전)");
            output.println("pick heal · 최대 HP의 " + ShopActions.HEAL_PERCENT + "% 회복 " + ShopActions.HEAL_PRICE + "골드");
            run.shopRelic().ifPresent(item -> output.println("pick relic · " + item.title() + " " + ShopActions.RELIC_PRICE + "골드 · " + item.description()));
            output.println("pick remove <카드번호> · 카드 제거 " + ShopActions.REMOVE_PRICE + "골드 · deck으로 번호 확인 (예: pick remove 3)");
        }
        int order = 1;
        for (ChoiceOption option : run.choices()) {
            var card = kind == ChoiceKind.UPGRADE ? option.card().upgrade() : option.card();
            String prefix = switch (kind) {
                case REWARD, SHOP -> "";
                case UPGRADE -> label(option.id()) + " " + option.card().displayName() + " → ";
                case REMOVE -> label(option.id()) + " ";
            };
            String price = run.priceOf(option.id()).map(value -> " · " + value + "골드").orElse("");
            output.println("  " + order++ + ". " + prefix
                    + card.displayName() + " (기력 " + card.cost() + price + ") - " + card.description()
                    + (card.rarity().special() ? " [" + card.rarity().displayName() + "]" : ""));
        }
        output.println("명령 안내: pick <1~" + run.choices().size() + "> (목록 순서)"
                + (kind == ChoiceKind.UPGRADE || kind == ChoiceKind.REMOVE
                        ? " / pick <카드번호>번 (예: pick " + label(run.choices().getFirst().id()) + ")" : "")
                + " / pick skip / leave / deck");
    }

    private void printWaiting() {
        long timeLeftMs = run.timeLeftMs();
        long seconds = timeLeftMs / 1000 + (timeLeftMs % 1000 == 0 ? 0 : 1);
        String kind = switch (run.phase().orElseThrow()) {
            case REWARD -> "보상을";
            case REMOVE -> "제거할 카드를";
            case SHOP -> "상점 상품을";
            default -> "강화할 카드를";
        };
        if (run.waiting().isEmpty()) {
            return;
        }
        if (run.waiting().contains(view.nickname())) {
            output.println(kind + " 고르는 중 (남은 시간 " + seconds + "초) · 아직: " + String.join(", ", run.waiting()));
        } else {
            output.println("다른 사람을 기다리는 중: " + String.join(", ", run.waiting()) + " (남은 시간 " + seconds + "초)");
        }
    }

    private void printRunSummary() {
        output.println("지나온 길: " + (run.path().isEmpty() ? "없음" : String.join(" → ", run.path())));
        output.println("총 라운드: " + run.totalRounds());
        output.println("명령 안내: ping (응답 속도), say <내용> (채팅) / leave (나가기)");
    }

    private void printHand() {
        output.println("내 손패:");
        if (battle.hand().isEmpty()) {
            output.println("손패가 비어 있습니다");
        }
        for (var card : battle.hand()) {
            var ref = card.card(); // 강화된 카드는 "콩+"와 강화 효과로 보인다
            output.println(label(card.id()) + " " + ref.displayName() + " (기력 "
                    + ref.cost() + ") - " + ref.description()
                    + (ref.rarity().special() ? " [" + ref.rarity().displayName() + "]" : ""));
        }
    }

}
