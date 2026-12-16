package chiikawa.server;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.Difficulty;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.NodeKind;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.ChatRules;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RejectCode;
import chiikawa.server.run.Run;
import chiikawa.server.run.RunResult;
import chiikawa.server.room.Room;
import chiikawa.server.room.RoomPhase;
import chiikawa.server.room.RoomResult;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.HashSet;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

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
    private final Map<Connection, Long> lastChat = new IdentityHashMap<>();
    private final LongSupplier clock;
    private final SecureRandom secrets = new SecureRandom();
    private final Map<String, String> sessions = new LinkedHashMap<>();
    private final Map<String, Long> reservedUntil = new LinkedHashMap<>();
    private final TurnTimer turnTimer;
    private long timerToken;
    private final Random random;
    // 게임이 시작되기 전과 모두 나간 뒤에는 null이다.
    private Run run;
    private final Set<String> rematchReady = new HashSet<>();
    // 타이머를 맞춘 마감의 번호, 그 마감이 시작된 시각, 제한 시간.
    private long timedSeq;
    private long timedStartNanos;
    private long timedLimitMs;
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
     * @param random       판(지도·전투)에 넘길 무작위 (시험에서는 시드를 고정한다)
     */
    GameLoop(Consumer<String> log, Function<LongConsumer, TurnTimer> timerFactory, Random random) {
        this(log, timerFactory, random, System::nanoTime);
    }

    GameLoop(Consumer<String> log, Function<LongConsumer, TurnTimer> timerFactory, Random random,
            LongSupplier clock) {
        this.log = log;
        this.clock = clock;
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

    /** 마감(차례·투표·선택)의 시간 초과를 작업 큐에 넣는다. 타이머 스레드에서 부른다. */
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
                // 빈 큐에서도 가장 이른 자리 만료 때 깬다. 전투·선택 타이머와 독립이다.
                Task task;
                if (reservedUntil.isEmpty()) {
                    task = tasks.take();
                } else {
                    long now = clock.getAsLong();
                    long delay = reservedUntil.values().stream().mapToLong(end -> end - now).min().orElseThrow();
                    task = tasks.poll(Math.max(0, delay), TimeUnit.NANOSECONDS);
                    expireReservations();
                    if (task == null) continue;
                }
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
            // 실제 TCP PING은 ClientSession에서 처리한다. 직접 호출도 게임 상태를 건드리지 않는다.
            case PING -> connection.send(Message.pong(message.fields().get(Message.TOKEN)));
            case HELLO -> handleHello(connection, message);
            case CHAT -> handleChat(connection, nickname, message);
            case SELECT -> apply(connection, who, type,
                    room.select(nickname, message.field(Message.CHARACTER).orElse(null)));
            case READY -> apply(connection, who, type, room.ready(nickname));
            case UNREADY -> apply(connection, who, type, room.unready(nickname));
            case START -> apply(connection, who, type, room.start(nickname));
            case REMATCH -> handleRematch(connection, nickname);
            case DIFFICULTY -> apply(connection, who, type,
                    room.setDifficulty(nickname, message.field(Message.DIFFICULTY).orElse(null)));
            case LEAVE -> {
                removeAndLeave(connection);
                connection.closeAfterFlush();
            }
            case END_TURN -> handleRunRequest(connection, nickname, who, type,
                    running -> running.endTurn(nickname));
            case PLAY -> handleRunRequest(connection, nickname, who, type,
                    running -> playCard(running, nickname, message));
            case VOTE -> handleRunRequest(connection, nickname, who, type,
                    running -> message.field(Message.NODE).map(node -> running.vote(nickname, node))
                            .orElseGet(() -> new RunResult.Rejected(RejectCode.BAD_FORMAT)));
            case CHOOSE -> handleRunRequest(connection, nickname, who, type,
                    running -> message.field(Message.OPTION).map(option -> running.choose(nickname, option))
                            .orElseGet(() -> new RunResult.Rejected(RejectCode.BAD_FORMAT)));
            case PONG, WELCOME, ROOM_STATE, GAME_START, REJECT, BATTLE_STATE, HAND, DECK, BATTLE_LOG, BATTLE_END,
                    RUN_MAP, RUN_STATE, RUN_STATS, CHOICES, RUN_LOG, REMATCH_STATE, CHAT_MESSAGE -> apply(connection, who, type,
                    new RoomResult.Rejected(RejectCode.UNKNOWN_COMMAND, false));
        }
    }

    void handleDisconnect(Connection connection) {
        String name = joined.get(connection);
        if (name == null) return;
        if (run == null || !sessions.containsKey(name)) {
            removeAndLeave(connection);
            return;
        }
        joined.remove(connection);
        lastChat.remove(connection);
        reservedUntil.put(name, clock.getAsLong() + TimeUnit.SECONDS.toNanos(Protocol.RESUME_SECONDS));
        log.accept("[재접속 대기] " + name);
    }

    void expireReservations() {
        long now = clock.getAsLong();
        for (String name : List.copyOf(reservedUntil.keySet())) {
            if (now - reservedUntil.get(name) >= 0) leave(name);
        }
    }

    /** 읽기 스레드는 큐에만 넣는다. 이름·제한·전체 전송은 같은 게임 작업 안에서 처리한다. */
    private void handleChat(Connection connection, String nickname, Message message) {
        if (nickname == null) {
            reject(connection, connection.describe(), MessageType.CHAT, RejectCode.NOT_JOINED);
            return;
        }
        String text = message.fields().get(Message.TEXT);
        RejectCode invalid = ChatRules.validate(text);
        if (invalid != null) {
            reject(connection, nickname, MessageType.CHAT, invalid);
            return;
        }
        long now = clock.getAsLong();
        Long previous = lastChat.get(connection);
        if (previous != null && now - previous < TimeUnit.MILLISECONDS.toNanos(Protocol.CHAT_INTERVAL_MS)) {
            reject(connection, nickname, MessageType.CHAT, RejectCode.CHAT_TOO_FAST);
            return;
        }
        lastChat.put(connection, now);
        broadcast(List.of(Message.chatMessage(nickname, ChatRules.normalize(text))));
    }

    /** 마감 시간 초과. 판이 없거나 지난 마감의 것이면 아무 일도 하지 않는다. */
    void handleTimeout(long seq) {
        if (run != null && timedLimitMs > 0 && seq == timerToken
                && run.timeout(timedSeq) instanceof RunResult.Accepted accepted) {
            sendRunResult(accepted);
        }
    }

    private void handleRematch(Connection connection, String nickname) {
        if (nickname == null) {
            reject(connection, connection.describe(), MessageType.REMATCH, RejectCode.NOT_JOINED);
        } else if (run == null || !run.phase().isOver()) {
            reject(connection, nickname, MessageType.REMATCH, RejectCode.NOT_FINISHED);
        } else {
            rematchReady.add(nickname);
            publishRematch();
        }
    }

    private void publishRematch() {
        var names = room.players().stream().map(PlayerEntry::nickname).toList();
        rematchReady.retainAll(names);
        var waiting = names.stream().filter(name -> !rematchReady.contains(name)).toList();
        if (!names.isEmpty() && waiting.isEmpty()) {
            cancelRunTimer();
            run = null;
            rematchReady.clear();
            room.returnToLobby();
            broadcast(List.of(room.snapshot()));
            log.accept("[다시 하기] 로비 복귀 " + names.size() + "명");
        } else if (!names.isEmpty()) {
            broadcast(List.of(Message.rematchState(names.stream().filter(rematchReady::contains).toList(), waiting)));
        }
    }

    private void cancelRunTimer() {
        timerToken++;
        timedLimitMs = 0;
        turnTimer.cancel();
    }

    private void handleRunRequest(Connection connection, String nickname, String who, MessageType request,
            Function<Run, RunResult> action) {
        if (nickname == null) {
            reject(connection, who, request, RejectCode.NOT_JOINED);
            return;
        }
        if (run == null) {
            reject(connection, who, request, switch (request) {
                case VOTE -> RejectCode.NOT_VOTING;
                case CHOOSE -> RejectCode.NOT_CHOOSING;
                default -> RejectCode.NOT_IN_BATTLE;
            });
            return;
        }
        switch (action.apply(run)) {
            case RunResult.Rejected rejected -> reject(connection, who, request, rejected.code());
            case RunResult.Accepted accepted -> {
                if (request == MessageType.END_TURN) {
                    log.accept("[턴 종료] " + who);
                }
                sendRunResult(accepted);
            }
        }
    }

    private static RunResult playCard(Run run, String nickname, Message message) {
        return message.field(Message.CARD)
                .map(card -> run.play(nickname, card, message.field(Message.TARGET).orElse(null)))
                .orElseGet(() -> new RunResult.Rejected(RejectCode.BAD_FORMAT));
    }

    private void handleHello(Connection connection, Message message) {
        if (message.fields().containsKey(Message.SESSION) && !joined.containsKey(connection)) {
            resume(connection, message);
            return;
        }
        RoomResult result = room.join(
                joined.containsKey(connection),
                message.field(Message.VERSION).orElse(null),
                message.field(Message.NICKNAME).orElse(null));
        String who = joined.containsKey(connection) ? joined.get(connection) : connection.describe();
        if (result instanceof RoomResult.Accepted accepted) {
            // 입장이 성공하면 WELCOME에 정리된 닉네임이 담겨 있다
            who = accepted.toRequester().get(0).field(Message.NICKNAME).orElseThrow();
            joined.put(connection, who);
            if ("1".equals(message.fields().get(Message.RESUME))) {
                byte[] bytes = new byte[32];
                secrets.nextBytes(bytes);
                String token = HexFormat.of().formatHex(bytes);
                sessions.put(who, token);
                result = new RoomResult.Accepted(List.of(Message.welcome(who).withField(Message.SESSION, token)),
                        accepted.toAll());
            }
        }
        apply(connection, who, MessageType.HELLO, result);
    }

    private void resume(Connection connection, Message hello) {
        expireReservations();
        String name = Protocol.normalizeNickname(hello.fields().get(Message.NICKNAME)).orElse("");
        String token = sessions.get(name);
        if (!String.valueOf(Protocol.VERSION).equals(hello.fields().get(Message.VERSION))) {
            apply(connection, connection.describe(), MessageType.HELLO,
                    new RoomResult.Rejected(RejectCode.VERSION_MISMATCH, true));
            return;
        }
        if (token == null || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),
                        hello.fields().get(Message.SESSION).getBytes(StandardCharsets.UTF_8))) {
            apply(connection, connection.describe(), MessageType.HELLO,
                    new RoomResult.Rejected(RejectCode.RESUME_INVALID, true));
            return;
        }
        if (!reservedUntil.containsKey(name)) {
            apply(connection, connection.describe(), MessageType.HELLO,
                    new RoomResult.Rejected(RejectCode.RESUME_BUSY, true));
            return;
        }
        reservedUntil.remove(name);
        joined.put(connection, name);
        connection.send(Message.welcome(name).withField(Message.SESSION, token));
        connection.send(room.snapshot());
        if (run != null) {
            connection.send(Message.gameStart(room.players()));
            run.reconnectSnapshot(name, timeLeftMs(System.nanoTime())).forEach(connection::send);
            if (run.phase().isOver()) {
                var names = room.players().stream().map(PlayerEntry::nickname).toList();
                connection.send(Message.rematchState(names.stream().filter(rematchReady::contains).toList(),
                        names.stream().filter(n -> !rematchReady.contains(n)).toList()));
            }
        }
        log.accept("[재접속] " + name);
    }

    /** 입장한 연결이면 목록에서 빼고 방에서 나가게 한 뒤 남은 사람들에게 알린다. 여러 번 불려도 한 번만 처리한다. */
    private void removeAndLeave(Connection connection) {
        lastChat.remove(connection);
        String nickname = joined.remove(connection);
        if (nickname == null) {
            return;
        }
        leave(nickname);
    }

    private void leave(String nickname) {
        sessions.remove(nickname);
        reservedUntil.remove(nickname);
        var leaderBefore = room.leader();
        if (room.leave(nickname) instanceof RoomResult.Accepted accepted) {
            logAccepted(nickname, MessageType.LEAVE, accepted);
            broadcast(accepted.toAll());
        }
        if (!room.leader().equals(leaderBefore)) {
            room.leader().ifPresent(leader -> log.accept("[방장 변경] " + leader));
        }
        rematchReady.remove(nickname);
        if (run == null) {
            return;
        }
        if (room.phase() == RoomPhase.WAITING) {
            // 지난 판의 시간 초과가 새로 들어온 사람에게 가지 않게 한다
            run = null;
            rematchReady.clear();
            cancelRunTimer();
        } else if (run.phase().isOver()) {
            publishRematch();
        } else if (run.leave(nickname) instanceof RunResult.Accepted accepted) {
            sendRunResult(accepted);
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
                    startRun();
                }
            }
        }
    }

    /** GAME_START를 보낸 같은 작업 안에서 부르므로 그 사이에 다른 요청이 끼어들지 않는다. */
    private void startRun() {
        rematchReady.clear();
        run = new Run(room.players(), random, room.difficulty());
        timedSeq = run.timerSeq();
        RunResult.Accepted accepted = (RunResult.Accepted) run.start();
        log.accept("[판 시작] 지도 " + run.map().nodes().size() + "칸"
                + (run.difficulty() == Difficulty.DEFAULT ? "" : ", 난이도 " + run.difficulty().displayName()));
        sendRunResult(accepted);
    }

    /**
     * Run이 담은 순서(004 contracts "보내는 순서") 그대로 보낸다. 남은 시간이 있는 메시지는
     * 보내기 직전에 실제 남은 시간으로 고친다.
     */
    private void sendRunResult(RunResult.Accepted accepted) {
        long now = System.nanoTime();
        restartTimerIfChanged(now);
        RunLogger logger = new RunLogger();
        for (RunResult.Outgoing outgoing : accepted.messages()) {
            Message message = withTimeLeft(outgoing.message(), now);
            logger.accept(message);
            if (outgoing.toAll()) {
                broadcast(List.of(message));
            } else {
                sendToPlayer(outgoing.to(), message);
            }
        }
    }

    private Message withTimeLeft(Message message, long now) {
        String timeLeft = message.fields().get(Message.TIME_LEFT_MS);
        if (timeLeft == null || timeLeft.equals("0")) {
            return message;
        }
        Map<String, String> fields = new LinkedHashMap<>(message.fields());
        fields.put(Message.TIME_LEFT_MS, String.valueOf(timeLeftMs(now)));
        return new Message(message.type(), fields);
    }

    /** 보낸 메시지를 서버 로그 한 줄로 남긴다. 전투 끝의 라운드는 같은 묶음의 BATTLE_STATE에서 읽는다. */
    private final class RunLogger {
        private Message lastBattleState;
        private boolean battleOpening;

        void accept(Message message) {
            switch (message.type()) {
                case BATTLE_LOG -> log.accept(describeBattleLog(message));
                case BATTLE_STATE -> {
                    lastBattleState = message;
                    if (battleOpening) {
                        battleOpening = false;
                        BattleEntries.MonsterEntry monster = BattleEntries.MonsterEntry.decode(
                                message.field(Message.MONSTER).orElseThrow());
                        long fighters = BattleEntries.BattlePlayerEntry.decodeList(
                                message.field(Message.PLAYERS).orElseThrow()).stream()
                                .filter(player -> !player.state().equals("LEFT")).count();
                        log.accept("[전투 시작] " + fighters + "명, " + monster.name() + " HP " + monster.hp());
                    }
                }
                case BATTLE_END -> {
                    String result = message.field(Message.RESULT).orElseThrow();
                    String round = lastBattleState == null ? "?"
                            : lastBattleState.field(Message.ROUND).orElseThrow();
                    log.accept("[전투 끝] " + (result.equals("VICTORY") ? "승리" : "패배") + " (라운드 " + round + ")");
                }
                case RUN_LOG -> {
                    String event = message.field(Message.EVENT).orElseThrow();
                    String target = message.field(Message.TARGET).orElseThrow();
                    String value = message.field(Message.VALUE).orElseThrow();
                    if (event.equals("MOVE")) {
                        NodeKind kind = NodeKind.valueOf(value);
                        battleOpening = kind.isBattle();
                        log.accept("[이동] " + target + " " + kind.displayName());
                    } else {
                        log.accept("[판] " + event + " " + target + (value.isEmpty() ? "" : " " + value));
                    }
                }
                case RUN_STATE -> {
                    String phase = message.field(Message.PHASE).orElseThrow();
                    String rounds = message.field(Message.TOTAL_ROUNDS).orElseThrow();
                    if (phase.equals("VICTORY")) {
                        log.accept("[판 끝] 최종 승리 (총 라운드 " + rounds + ")");
                    } else if (phase.equals("DEFEAT")) {
                        log.accept("[판 끝] 패배 (" + message.field(Message.FLOOR).orElseThrow() + "층, 총 라운드 "
                                + rounds + ")");
                    }
                }
                default -> {
                }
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
            case Message.RESCUE -> "[동료 구조] " + actor + targetsOf(message);
            case "DOWN" -> "[쓰러짐] " + actor;
            case "LEFT" -> "[연결 끊김] " + actor;
            default -> "[카드] " + actor + " " + CardRef.parse(action).displayName() + targetsOf(message);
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

    /** 마감 번호가 바뀌었으면 새 마감으로 타이머를 맞춘다. 마감이 없으면(몬스터 차례, 판 끝) 멈춘다. */
    private void restartTimerIfChanged(long now) {
        if (run.timerSeq() == timedSeq) {
            return;
        }
        timedSeq = run.timerSeq();
        timedStartNanos = now;
        timedLimitMs = run.timerLimitMs();
        timerToken++;
        if (timedLimitMs > 0) {
            turnTimer.schedule(timerToken, timedLimitMs);
        } else {
            turnTimer.cancel();
        }
    }

    private long timeLeftMs(long now) {
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(now - timedStartNanos);
        return Math.max(0, timedLimitMs - elapsedMs);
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
            case START -> log.accept("[방장 시작] " + who);
            case DIFFICULTY -> log.accept("[난이도] " + who + " " + room.difficulty().displayName());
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
