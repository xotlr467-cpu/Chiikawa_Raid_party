package chiikawa.server;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RejectCode;
import chiikawa.server.battle.Battle;
import chiikawa.server.battle.BattleResult;
import chiikawa.server.room.Room;
import chiikawa.server.room.RoomPhase;
import chiikawa.server.room.RoomResult;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.StringJoiner;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongConsumer;

/**
 * 게임 스레드. 작업 큐에서 하나씩 꺼내 방(Room)에 맡기고, 결과를 연결들에 나눠 보낸다.
 * 방 상태와 입장 목록은 이 스레드만 만지므로 락이 필요 없다 (research.md 4번).
 * 같은 캐릭터를 거의 동시에 요청하면 큐에 먼저 들어온 요청이 이긴다.
 */
public final class GameLoop {

    private sealed interface Task {
        record Received(Connection connection, Message message) implements Task {
        }

        record Disconnected(Connection connection) implements Task {
        }

        record Timeout(long turnSeq) implements Task {
        }

        record Stop() implements Task {
        }
    }

    private final Consumer<String> log;
    private final BlockingQueue<Task> tasks = new LinkedBlockingQueue<>();
    private final Room room = new Room();
    // 입장한 연결 → 닉네임. 넣은 순서와 관계없이 연결 객체 자체로 구분한다.
    private final Map<Connection, String> joined = new IdentityHashMap<>();
    private final TurnTimer turnTimer;
    private final Random random;
    // 게임이 시작되기 전과 모두 나간 뒤에는 null이다.
    private Battle battle;
    // 타이머를 맞춘 차례의 turnSeq와 그 차례가 시작된 시각.
    private long timedTurnSeq;
    private long turnStartedNanos;
    private Thread thread;

    /** 로그를 표준 출력에 쓴다. */
    public GameLoop() {
        this(System.out::println);
    }

    /** @param log 한 줄씩 받을 로그 출력처 */
    public GameLoop(Consumer<String> log) {
        this(log, ScheduledTurnTimer::new, new Random());
    }

    /**
     * @param timerFactory 시간이 다 되면 부를 작업을 받아 타이머를 만드는 함수
     * @param random       전투에 넘길 무작위 (시험에서는 시드를 고정한다)
     */
    GameLoop(Consumer<String> log, Function<LongConsumer, TurnTimer> timerFactory, Random random) {
        this.log = log;
        this.turnTimer = timerFactory.apply(this::submitTimeout);
        this.random = random;
    }

    // ---- 다른 스레드(읽기 스레드)에서 부르는 메서드 ----

    /** 받은 메시지를 작업 큐에 넣는다. */
    public void submitMessage(Connection connection, Message message) {
        tasks.add(new Task.Received(connection, message));
    }

    /** 연결 끊김을 작업 큐에 넣는다. */
    public void submitDisconnect(Connection connection) {
        tasks.add(new Task.Disconnected(connection));
    }

    /** 턴 시간 초과를 작업 큐에 넣는다. 타이머 스레드에서 부른다. */
    public void submitTimeout(long turnSeq) {
        tasks.add(new Task.Timeout(turnSeq));
    }

    public synchronized void start() {
        if (thread != null) {
            throw new IllegalStateException("이미 시작했습니다");
        }
        thread = new Thread(this::run, "game-loop");
        thread.start();
    }

    /** 지금까지 들어온 작업을 처리한 뒤 게임 스레드를 끝낸다. */
    public synchronized void stop() throws InterruptedException {
        turnTimer.close();
        if (thread == null) {
            return;
        }
        tasks.add(new Task.Stop());
        thread.join();
        thread = null;
    }

    private void run() {
        try {
            while (true) {
                Task task = tasks.take();
                switch (task) {
                    case Task.Received received -> handleMessage(received.connection(), received.message());
                    case Task.Disconnected disconnected -> handleDisconnect(disconnected.connection());
                    case Task.Timeout timeout -> handleTimeout(timeout.turnSeq());
                    case Task.Stop stop -> {
                        return;
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- 게임 스레드에서만 부르는 메서드 (시험에서는 직접 부른다) ----

    void handleMessage(Connection connection, Message message) {
        String nickname = joined.get(connection);
        String who = nickname != null ? nickname : connection.describe();
        MessageType type = message.type();
        switch (type) {
            case HELLO -> handleHello(connection, message);
            case SELECT -> apply(connection, who, type,
                    room.select(nickname, message.field(Message.CHARACTER).orElse(null)));
            case READY -> apply(connection, who, type, room.ready(nickname));
            case UNREADY -> apply(connection, who, type, room.unready(nickname));
            case LEAVE -> {
                removeAndLeave(connection);
                connection.closeAfterFlush();
            }
            case END_TURN -> handleBattleRequest(connection, nickname, who, type,
                    running -> running.endTurn(nickname));
            case PLAY -> handleBattleRequest(connection, nickname, who, type,
                    running -> playCard(running, nickname, message));
            // 지도·선택은 004 US1·US2에서 Run에 넘긴다. 그 전에는 판이 없으므로 거절한다.
            case VOTE -> reject(connection, who, type, nickname == null ? RejectCode.NOT_JOINED : RejectCode.NOT_VOTING);
            case CHOOSE -> reject(connection, who, type,
                    nickname == null ? RejectCode.NOT_JOINED : RejectCode.NOT_CHOOSING);
            case WELCOME, ROOM_STATE, GAME_START, REJECT, BATTLE_STATE, HAND, BATTLE_LOG, BATTLE_END,
                    RUN_MAP, RUN_STATE, CHOICES, RUN_LOG -> apply(connection, who, type,
                    new RoomResult.Rejected(RejectCode.UNKNOWN_COMMAND, false));
        }
    }

    void handleDisconnect(Connection connection) {
        removeAndLeave(connection);
    }

    /** 턴 시간 초과. 전투가 없거나 지난 턴의 것이면 아무 일도 하지 않는다. */
    void handleTimeout(long turnSeq) {
        if (battle != null && battle.timeout(turnSeq) instanceof BattleResult.Accepted accepted) {
            sendBattleResult(accepted);
        }
    }

    private void handleBattleRequest(Connection connection, String nickname, String who, MessageType request,
            Function<Battle, BattleResult> action) {
        if (nickname == null) {
            reject(connection, who, request, RejectCode.NOT_JOINED);
            return;
        }
        if (battle == null) {
            reject(connection, who, request, RejectCode.NOT_IN_BATTLE);
            return;
        }
        switch (action.apply(battle)) {
            case BattleResult.Rejected rejected -> reject(connection, who, request, rejected.code());
            case BattleResult.Accepted accepted -> {
                if (request == MessageType.END_TURN) {
                    log.accept("[턴 종료] " + who);
                }
                sendBattleResult(accepted);
            }
        }
    }

    private static BattleResult playCard(Battle battle, String nickname, Message message) {
        return message.field(Message.CARD)
                .map(card -> battle.play(nickname, card, message.field(Message.TARGET).orElse(null)))
                .orElseGet(() -> new BattleResult.Rejected(RejectCode.BAD_FORMAT));
    }

    private void handleHello(Connection connection, Message message) {
        RoomResult result = room.join(
                joined.containsKey(connection),
                message.field(Message.VERSION).orElse(null),
                message.field(Message.NICKNAME).orElse(null));
        String who = joined.containsKey(connection) ? joined.get(connection) : connection.describe();
        if (result instanceof RoomResult.Accepted accepted) {
            // 입장이 성공하면 WELCOME에 정리된 닉네임이 담겨 있다
            who = accepted.toRequester().get(0).field(Message.NICKNAME).orElseThrow();
            joined.put(connection, who);
        }
        apply(connection, who, MessageType.HELLO, result);
    }

    /** 입장한 연결이면 목록에서 빼고 방에서 나가게 한 뒤 남은 사람들에게 알린다. 여러 번 불려도 한 번만 처리한다. */
    private void removeAndLeave(Connection connection) {
        String nickname = joined.remove(connection);
        if (nickname == null) {
            return;
        }
        apply(connection, nickname, MessageType.LEAVE, room.leave(nickname));
        if (battle == null) {
            return;
        }
        if (room.phase() == RoomPhase.WAITING) {
            // 지난 전투의 시간 초과가 새로 들어온 사람에게 가지 않게 한다
            battle = null;
            turnTimer.cancel();
        } else if (battle.leave(nickname) instanceof BattleResult.Accepted accepted) {
            sendBattleResult(accepted);
        }
    }

    private void reject(Connection requester, String who, MessageType request, RejectCode code) {
        apply(requester, who, request, new RoomResult.Rejected(code, false));
    }

    /** @param who 로그에 쓸 요청자 (닉네임, 입장 전이면 연결 이름) */
    private void apply(Connection requester, String who, MessageType request, RoomResult result) {
        switch (result) {
            case RoomResult.Rejected rejected -> {
                log.accept("[거절] " + who + " " + request + " " + rejected.code());
                requester.send(Message.reject(request, rejected.code()));
                if (rejected.closeConnection()) {
                    requester.closeAfterFlush();
                }
            }
            case RoomResult.Accepted accepted -> {
                logAccepted(who, request, accepted);
                accepted.toRequester().forEach(requester::send);
                broadcast(accepted.toAll());
                if (accepted.toAll().stream().anyMatch(message -> message.type() == MessageType.GAME_START)) {
                    startBattle();
                }
            }
        }
    }

    /** GAME_START를 보낸 같은 작업 안에서 부르므로 그 사이에 다른 요청이 끼어들지 않는다. */
    private void startBattle() {
        battle = new Battle(room.players(), random);
        timedTurnSeq = battle.turnSeq();
        if (battle.start() instanceof BattleResult.Accepted accepted) {
            BattleEntries.MonsterEntry monster = BattleEntries.MonsterEntry.decode(
                    accepted.toAll().get(0).field(Message.MONSTER).orElseThrow());
            log.accept("[전투 시작] " + room.players().size() + "명, " + monster.name() + " HP " + monster.hp());
            sendBattleResult(accepted);
        }
    }

    /** 규약의 보내는 순서대로 보낸다: BATTLE_LOG → HAND(본인) → BATTLE_STATE·BATTLE_END. */
    private void sendBattleResult(BattleResult.Accepted accepted) {
        long now = System.nanoTime();
        restartTimerIfTurnChanged(now);
        logBattleResult(accepted);
        broadcast(accepted.logs());
        accepted.hands().forEach(this::sendToPlayer);
        for (Message message : accepted.toAll()) {
            broadcast(List.of(message.type() == MessageType.BATTLE_STATE
                    ? battle.snapshot(timeLeftMs(now))
                    : message));
        }
    }

    private void logBattleResult(BattleResult.Accepted accepted) {
        accepted.logs().forEach(message -> log.accept(describeBattleLog(message)));
        for (Message message : accepted.toAll()) {
            if (message.type() == MessageType.BATTLE_END) {
                String result = message.field(Message.RESULT).orElseThrow();
                String round = accepted.toAll().get(0).field(Message.ROUND).orElseThrow();
                log.accept("[전투 끝] " + (result.equals("VICTORY") ? "승리" : "패배") + " (라운드 " + round + ")");
            }
        }
    }

    private static String describeBattleLog(Message message) {
        String actor = message.field(Message.ACTOR).orElseThrow();
        String action = message.field(Message.ACTION).orElseThrow();
        if (actor.equals(BattleEntries.MONSTER_TARGET)) {
            return "[몬스터] " + MonsterAction.valueOf(action).displayName() + targetsOf(message);
        }
        return switch (action) {
            case "TIMEOUT" -> "[시간 초과] " + actor;
            case "DOWN" -> "[쓰러짐] " + actor;
            case "LEFT" -> "[연결 끊김] " + actor;
            default -> "[카드] " + actor + " " + CardKind.valueOf(action).displayName() + targetsOf(message);
        };
    }

    /** 효과를 받은 대상들. 아무 변화가 없었으면 빈 문자열이다. */
    private static String targetsOf(Message message) {
        List<String> targets = BattleEntries.EffectEntry.decodeList(message.field(Message.EFFECTS).orElseThrow())
                .stream().map(BattleEntries.EffectEntry::target).distinct().toList();
        return targets.isEmpty() ? "" : " → " + String.join(", ", targets);
    }

    /** 그 사이 나간 사람에게는 보내지 않는다. */
    private void sendToPlayer(String nickname, Message message) {
        joined.forEach((connection, joinedNickname) -> {
            if (joinedNickname.equals(nickname)) {
                connection.send(message);
            }
        });
    }

    private void restartTimerIfTurnChanged(long now) {
        if (battle.turnSeq() == timedTurnSeq) {
            return;
        }
        timedTurnSeq = battle.turnSeq();
        turnStartedNanos = now;
        if (battle.currentTurn().isPresent()) {
            turnTimer.schedule(timedTurnSeq, Battle.TURN_LIMIT_MS);
        } else {
            turnTimer.cancel();
        }
    }

    private long timeLeftMs(long now) {
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(now - turnStartedNanos);
        return Math.max(0, Battle.TURN_LIMIT_MS - elapsedMs);
    }

    /** 상태가 바뀐 요청만 남긴다 (같은 캐릭터 재선택 등 변화 없는 요청은 남기지 않는다). */
    private void logAccepted(String who, MessageType request, RoomResult.Accepted accepted) {
        if (accepted.toAll().isEmpty()) {
            return;
        }
        String count = " (" + room.players().size() + "/" + Protocol.MAX_PLAYERS + ")";
        switch (request) {
            case HELLO -> log.accept("[입장] " + who + count);
            case LEAVE -> log.accept("[퇴장] " + who + count);
            case SELECT -> log.accept("[선택] " + who + " " + characterOf(who));
            case READY -> log.accept("[준비] " + who);
            case UNREADY -> log.accept("[준비 취소] " + who);
            default -> {
            }
        }
        for (Message message : accepted.toAll()) {
            if (message.type() == MessageType.GAME_START) {
                log.accept("[시작] " + describePlayers(room.players()));
            }
        }
    }

    private String characterOf(String nickname) {
        for (PlayerEntry player : room.players()) {
            if (player.nickname().equals(nickname) && player.character() != null) {
                return player.character().displayName();
            }
        }
        return "-";
    }

    private static String describePlayers(List<PlayerEntry> players) {
        StringJoiner joiner = new StringJoiner(", ");
        for (int i = 0; i < players.size(); i++) {
            PlayerEntry player = players.get(i);
            joiner.add("P" + (i + 1) + " " + player.nickname() + "-" + player.character().displayName());
        }
        return joiner.toString();
    }

    private void broadcast(List<Message> messages) {
        for (Message message : messages) {
            for (Connection connection : joined.keySet()) {
                connection.send(message);
            }
        }
    }
}
