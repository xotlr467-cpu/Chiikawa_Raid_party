package chiikawa.client;

import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * 서버에서 받은 전투 상태를 화면과 독립적으로 보관한다.
 * 남은 시간 표시는 수신 시각 기준으로 줄이지만 턴·HP·기력·카드 효과는 계산하지 않는다.
 * RoomView처럼 수신 스레드와 화면 사이의 접근을 동기화한다.
 */
public final class BattleView {
    private static final int MAX_LOGS = 10;

    private final LongSupplier nanoTime;
    private String nickname;
    private int round;
    private String turn = "";
    private String result = "ONGOING";
    private MonsterEntry monster;
    private MonsterKind monsterKind;
    private boolean rescueAvailable;
    private String intentTarget = "";
    private int bossPhase = 1;
    private List<BattlePlayerEntry> players = List.of();
    private List<HandCard> hand = List.of();
    private final Deque<Message> logs = new ArrayDeque<>();
    private long receivedAtNanos;
    private long receivedTimeLeftMs;

    public BattleView() {
        this(System::nanoTime);
    }

    /** 시험에서는 잠들지 않고 시간 경과를 확인할 수 있다. */
    BattleView(LongSupplier nanoTime) {
        this.nanoTime = Objects.requireNonNull(nanoTime);
    }

    public synchronized void accept(Message message) {
        switch (message.type()) {
            case WELCOME -> nickname = required(message, Message.NICKNAME);
            case BATTLE_STATE -> acceptState(message);
            case HAND -> hand = HandCard.decodeList(required(message, Message.CARDS));
            case BATTLE_LOG -> {
                required(message, Message.ACTOR);
                required(message, Message.ACTION);
                EffectEntry.decodeList(required(message, Message.EFFECTS));
                logs.addLast(message);
                if (logs.size() > MAX_LOGS) {
                    logs.removeFirst();
                }
            }
            case BATTLE_END -> {
                String nextResult = result(required(message, Message.RESULT));
                if (nextResult.equals("ONGOING")) {
                    throw new IllegalArgumentException("전투 종료 결과가 아닙니다");
                }
                rescueAvailable = false;
                intentTarget = "";
                result = nextResult;
                turn = "";
                receivedTimeLeftMs = 0;
            }
            default -> { /* 요청이나 거절로 서버가 보낸 전투 상태를 예측해서 바꾸지 않는다. */ }
        }
    }

    private void acceptState(Message message) {
        // 모든 필드를 해석한 뒤 함께 교체한다. 잘못된 메시지가 기존 상태를 일부만 바꾸면 안 된다.
        int nextRound = Integer.parseInt(required(message, Message.ROUND));
        String nextTurn = required(message, Message.TURN);
        long nextTimeLeftMs = Long.parseLong(required(message, Message.TIME_LEFT_MS));
        String nextResult = result(required(message, Message.RESULT));
        MonsterEntry nextMonster = MonsterEntry.decode(required(message, Message.MONSTER));
        List<BattlePlayerEntry> nextPlayers = BattlePlayerEntry.decodeList(required(message, Message.PLAYERS));
        MonsterKind nextKind = message.field(Message.MONSTER_KIND).map(MonsterKind::valueOf).orElse(null);
        int nextBossPhase = message.field(Message.BOSS_PHASE).map(Integer::parseInt).orElse(1);
        if (nextBossPhase != 1 && (nextBossPhase != 2 || nextKind != MonsterKind.ANOKO)) {
            throw new IllegalArgumentException("보스 페이즈가 올바르지 않습니다");
        }
        if (nextRound < 1 || nextTimeLeftMs < 0) {
            throw new IllegalArgumentException("라운드 또는 남은 시간이 올바르지 않습니다");
        }
        long nextReceivedAtNanos = nanoTime.getAsLong();
        if (!result.equals("ONGOING") && nextResult.equals("ONGOING")) {
            // 004: 지난 전투가 끝난 뒤 새 전투가 열렸다. 지난 전투 기록이 섞이지 않게 비운다.
            logs.clear();
        }
        round = nextRound;
        turn = nextTurn;
        result = nextResult;
        monster = nextMonster;
        monsterKind = nextKind;
        rescueAvailable = nextResult.equals("ONGOING") && message.field(Message.RESCUE_AVAILABLE).map(Boolean::parseBoolean).orElse(false);
        intentTarget = nextResult.equals("ONGOING") && nextMonster.intent().damageOne() > 0
                ? message.field(Message.INTENT_TARGET).orElse("") : "";
        bossPhase = nextBossPhase;
        players = nextPlayers;
        receivedTimeLeftMs = nextTimeLeftMs;
        receivedAtNanos = nextReceivedAtNanos;
    }

    public synchronized String nickname() { return nickname; }
    public synchronized int round() { return round; }
    public synchronized String turn() { return turn; }
    public synchronized String result() { return result; }
    /** 첫 BATTLE_STATE를 받기 전에는 null이다. */
    public synchronized MonsterEntry monster() { return monster; }
    /** 몬스터 종류. 받지 못했으면(버전 1 형식) null이다. */
    public synchronized MonsterKind monsterKind() { return monsterKind; }
    public synchronized boolean rescueAvailable() { return rescueAvailable; }
    public synchronized String intentTarget() { return intentTarget; }
    public synchronized int bossPhase() { return bossPhase; }
    public synchronized List<BattlePlayerEntry> players() { return players; }
    public synchronized List<HandCard> hand() { return hand; }
    public synchronized List<Message> logs() { return List.copyOf(logs); }

    public synchronized long timeLeftMs() {
        if (!result.equals("ONGOING") || receivedTimeLeftMs == 0) {
            return 0;
        }
        long elapsedMs = Math.max(0, TimeUnit.NANOSECONDS.toMillis(nanoTime.getAsLong() - receivedAtNanos));
        return Math.max(0, receivedTimeLeftMs - elapsedMs);
    }

    public synchronized boolean isMyTurn() {
        return nickname != null && result.equals("ONGOING") && nickname.equals(turn);
    }

    private static String required(Message message, String key) {
        return message.field(key).orElseThrow(() -> new IllegalArgumentException("필수 항목이 없습니다: " + key));
    }

    private static String result(String value) {
        return switch (value) {
            case "ONGOING", "VICTORY", "DEFEAT" -> value;
            default -> throw new IllegalArgumentException("알 수 없는 전투 결과입니다");
        };
    }
}
