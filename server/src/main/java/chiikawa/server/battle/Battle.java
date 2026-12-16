package chiikawa.server.battle;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Difficulty;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.TargetKind;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RejectCode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * 전투 규칙. 소켓·스레드·시간을 모르는 순수 로직이며, 게임 스레드(GameLoop)에서만 호출한다.
 * 상태 전이와 요청별 검사 순서는 specs/002-ts-turn-battle/data-model.md를 그대로 따른다.
 * 무작위는 생성자로 받은 random만 쓴다.
 */
public final class Battle {

    /** 플레이어 한 차례의 제한 시간. 시간을 재는 일은 GameLoop가 맡는다. */
    public static final long TURN_LIMIT_MS = 45000;

    /** 시작 전이거나 끝나서 아무도 행동하지 않는 상태. */
    private static final int NO_TURN = -2;
    private static final int MONSTER_TURN = -1;
    private static final String TIMEOUT_ACTION = "TIMEOUT";
    private static final String DOWN_ACTION = "DOWN";
    private static final String LEFT_ACTION = "LEFT";

    private final List<Seat> seats;
    private final List<BattlePlayer> players;
    private final Monster monster;
    private final Random random;
    private final RunStatistics statistics;
    private final TeamRescue rescue;
    private int round;
    /** 지금 차례인 플레이어의 인덱스, 또는 MONSTER_TURN, NO_TURN. */
    private int turn = NO_TURN;
    private long turnSeq;
    private BattleOutcome result = BattleOutcome.ONGOING;
    /** 예고한 한 명 공격의 대상. 한 명 공격 예고가 없거나 전투가 끝났으면 null. 실행할 때 이 사람을 친다. */
    private BattlePlayer intentTarget;

    /**
     * 002 전투: 시작 덱, 최대 HP, 데카츠요으로 시작한다. 시험에서 쓴다.
     *
     * @param roomPlayers 방 플레이어 (들어온 순서, 1~3명, 모두 캐릭터를 고른 상태)
     * @param random      덱 섞기와 몬스터 대상 고르기에 쓴다
     */
    public Battle(List<PlayerEntry> roomPlayers, Random random) {
        this(startingSeats(roomPlayers), MonsterKind.DEKATSUYO, random);
    }

    /**
     * 004: 판이 넘겨 준 시작값으로 전투를 만든다. 몬스터 HP는 연결된 사람 수로 정한다.
     *
     * @param seats 들어온 순서, 1~3명. 싸울 수 있는 사람이 한 명 이상
     */
    public Battle(List<Seat> seats, MonsterKind monsterKind, Random random) {
        this(seats, monsterKind, random, new RunStatistics(seats.stream().map(Seat::nickname).toList()));
    }

    public Battle(List<Seat> seats, MonsterKind monsterKind, Random random, RunStatistics statistics) {
        this(seats, monsterKind, random, statistics, 0);
    }

    public Battle(List<Seat> seats, MonsterKind monsterKind, Random random, RunStatistics statistics, int openingShield) {
        this(seats, monsterKind, random, statistics, openingShield, null);
    }

    public Battle(List<Seat> seats, MonsterKind monsterKind, Random random, RunStatistics statistics,
                  int openingShield, TeamRescue rescue) {
        this(seats, monsterKind, random, statistics, openingShield, rescue, Difficulty.DEFAULT);
    }

    /** 019: 난이도에 따라 몬스터 최대 HP에 배율을 건다. */
    public Battle(List<Seat> seats, MonsterKind monsterKind, Random random, RunStatistics statistics,
                  int openingShield, TeamRescue rescue, Difficulty difficulty) {
        this.rescue = rescue;
        if (seats.isEmpty() || seats.size() > Protocol.MAX_PLAYERS) {
            throw new IllegalArgumentException("인원이 올바르지 않습니다: " + seats.size());
        }
        if (seats.stream().noneMatch(Seat::canFight)) {
            throw new IllegalArgumentException("싸울 수 있는 사람이 없습니다");
        }
        this.random = random;
        this.statistics = statistics;
        this.seats = List.copyOf(seats);
        List<BattlePlayer> created = new ArrayList<>();
        for (Seat seat : seats) {
            BattlePlayer player = new BattlePlayer(seat.nickname(), seat.character(), seat.hp(), seat.maxHp(),
                    new CardPile(seat.deck(), random));
            if (!seat.connected()) {
                player.markLeft();
            } else if (seat.hp() == 0) {
                player.markDown();
            } else {
                player.setShield(openingShield);
            }
            created.add(player);
        }
        this.players = List.copyOf(created);
        int connected = (int) seats.stream().filter(Seat::connected).count();
        this.monster = Monster.of(monsterKind, connected, difficulty);
    }

    /** 방 플레이어의 시작값: 최대 HP, 시작 덱(카드 번호 c1부터 차례로). */
    public static List<Seat> startingSeats(List<PlayerEntry> roomPlayers) {
        List<Seat> seats = new ArrayList<>();
        int nextCardId = 1;
        for (PlayerEntry entry : roomPlayers) {
            if (entry.character() == null) {
                throw new IllegalArgumentException("캐릭터를 고르지 않았습니다: " + entry.nickname());
            }
            List<Card> deck = new ArrayList<>();
            for (CardKind kind : StartingDecks.of(entry.character())) {
                deck.add(new Card("c" + nextCardId, kind));
                nextCardId += 1;
            }
            int maxHp = entry.character().maxHp();
            seats.add(new Seat(entry.nickname(), entry.character(), maxHp, maxHp, deck, true));
        }
        return seats;
    }

    /** 끝난 뒤(또는 지금)의 HP와 연결 상태. 덱은 시작할 때 받은 그대로이다. */
    public List<Seat> seats() {
        List<Seat> result = new ArrayList<>();
        for (int i = 0; i < seats.size(); i++) {
            Seat seat = seats.get(i);
            BattlePlayer player = players.get(i);
            result.add(new Seat(seat.nickname(), seat.character(), player.hp(), seat.maxHp(), seat.deck(),
                    player.state() != BattlePlayer.State.LEFT));
        }
        return result;
    }

    public BattleOutcome outcome() {
        return result;
    }

    /** 지금 라운드. 시작 전이면 0. */
    public int round() {
        return round;
    }

    public MonsterKind monsterKind() {
        return monster.kind();
    }

    /** 지금 차례인 플레이어의 닉네임. 몬스터 차례이거나 시작 전·끝난 뒤면 빈 값. */
    public Optional<String> currentTurn() {
        return isPlayerTurn() ? Optional.of(players.get(turn).nickname()) : Optional.empty();
    }

    /** 재접속한 본인에게만 보낼 손패. 새 카드는 뽑지 않는다. */
    public Message handSnapshot(String nickname) {
        return Message.hand(player(nickname).handCards());
    }

    /** 차례가 바뀔 때마다 1 늘어나는 번호. 지난 턴의 시간 초과를 가려낼 때 쓴다. */
    public long turnSeq() {
        return turnSeq;
    }

    /** @param timeLeftMs 플레이어 차례의 남은 시간. 플레이어 차례가 아니면 무시하고 0을 보낸다 */
    public Message snapshot(long timeLeftMs) {
        var state = Message.battleState(round, turnKey(), isPlayerTurn() ? timeLeftMs : 0, result.name(),
                monster.toEntry(), players.stream().map(BattlePlayer::toEntry).toList(), monster.kind());
        if (monster.kind() == MonsterKind.ANOKO) {
            state = state.withField(Message.BOSS_PHASE, String.valueOf(monster.phase()));
        }
        if (canRescue()) state = state.withField(Message.RESCUE_AVAILABLE, "true");
        Optional<String> target = intentTarget();
        return target.isPresent() ? state.withField(Message.INTENT_TARGET, target.get()) : state;
    }

    /** 예고한 한 명 공격의 대상 닉네임. 한 명 공격 예고가 없거나 시작 전·끝난 뒤면 빈 값. */
    public Optional<String> intentTarget() {
        return result == BattleOutcome.ONGOING && intentTarget != null
                ? Optional.of(intentTarget.nickname()) : Optional.empty();
    }

    /** 전투 시작. 한 번만 부른다. */
    public BattleResult start() {
        if (round != 0) {
            throw new IllegalStateException("이미 시작했습니다");
        }
        round = 1;
        applyRoundStartPassives();
        beginPlayerTurn(firstAliveFrom(0));
        refreshIntentTarget(true);
        return accepted(List.of(), players.get(turn));
    }

    /**
     * 카드 사용. 검사 순서는 data-model.md "요청별 검사 순서"의 PLAY이다.
     *
     * @param target 대상. 생략했으면 null
     */
    public BattleResult play(String nickname, String cardId, String target) {
        Optional<BattleResult> notAllowed = rejectUnlessTurnOf(nickname);
        if (notAllowed.isPresent()) {
            return notAllowed.get();
        }
        BattlePlayer user = players.get(turn);
        if (Message.RESCUE.equals(cardId)) return rescueAlly(user, target);
        Optional<Card> card = user.pile().findInHand(cardId);
        if (card.isEmpty()) {
            return new BattleResult.Rejected(RejectCode.CARD_NOT_IN_HAND);
        }
        CardRef kind = card.get().card();
        if (user.energy() < kind.cost()) {
            return new BattleResult.Rejected(RejectCode.NOT_ENOUGH_ENERGY);
        }
        Optional<List<BattlePlayer>> targets = findTargets(kind.target(), user, target);
        if (targets.isEmpty()) {
            return new BattleResult.Rejected(RejectCode.TARGET_INVALID);
        }

        user.setEnergy(user.energy() - kind.cost());
        List<BattleEntries.EffectEntry> effects = EffectResolver.resolve(kind, user, targets.get(), monster);
        statistics.card(nickname, effects);
        if (kind.kind().exhausts()) {
            user.pile().exhaust(card.get());
        } else {
            user.pile().discard(card.get());
        }
        List<Message> logs = new ArrayList<>();
        logs.add(Message.battleLog(user.nickname(), kind.key(), effects));
        settle(logs);
        if (result == BattleOutcome.ONGOING && !user.isAlive()) {
            return finishTurn(logs);
        }
        return accepted(logs, user);
    }

    private boolean canRescue() {
        return rescue != null && rescue.available() && result == BattleOutcome.ONGOING
                && players.stream().anyMatch(p -> p.state() == BattlePlayer.State.DOWN);
    }

    private BattleResult rescueAlly(BattlePlayer user, String target) {
        if (!canRescue() || target == null) return new BattleResult.Rejected(RejectCode.TARGET_INVALID);
        var fallen = findPlayer(target).filter(p -> p.state() == BattlePlayer.State.DOWN);
        if (fallen.isEmpty()) return new BattleResult.Rejected(RejectCode.TARGET_INVALID);
        if (user.energy() < Message.RESCUE_COST) return new BattleResult.Rejected(RejectCode.NOT_ENOUGH_ENERGY);
        int hp = rescue.use(fallen.get());
        user.setEnergy(user.energy() - Message.RESCUE_COST);
        var log = Message.battleLog(user.nickname(), Message.RESCUE,
                List.of(new BattleEntries.EffectEntry(target, "HEAL", hp)));
        return accepted(List.of(log));
    }

    /** 턴 종료. 검사 순서는 data-model.md "요청별 검사 순서"의 END_TURN이다. */
    public BattleResult endTurn(String nickname) {
        return rejectUnlessTurnOf(nickname).orElseGet(() -> finishTurn(new ArrayList<>()));
    }

    /** 시간 초과. 지금 차례의 것이면 턴 종료와 같이 처리하고, 지난 턴의 것이면 무시한다. */
    public BattleResult timeout(long turnSeq) {
        if (turnSeq != this.turnSeq || !isPlayerTurn()) {
            return BattleResult.Accepted.unchanged();
        }
        List<Message> logs = new ArrayList<>();
        logs.add(Message.battleLog(players.get(turn).nickname(), TIMEOUT_ACTION, List.of()));
        return finishTurn(logs);
    }

    /** 연결 끊김 또는 나가기. 끝난 전투이거나 이미 나간 사람이면 아무 일도 하지 않는다. */
    public BattleResult leave(String nickname) {
        Optional<BattlePlayer> leaving = findPlayer(nickname);
        if (result != BattleOutcome.ONGOING || leaving.isEmpty()
                || leaving.get().state() == BattlePlayer.State.LEFT) {
            return BattleResult.Accepted.unchanged();
        }
        boolean wasTurn = currentTurn().filter(nickname::equals).isPresent();
        leaving.get().markLeft();
        statistics.leave(nickname);
        List<Message> logs = new ArrayList<>();
        logs.add(Message.battleLog(nickname, LEFT_ACTION, List.of()));
        settle(logs);
        return result == BattleOutcome.ONGOING && wasTurn ? finishTurn(logs) : accepted(logs);
    }

    /** 시험에서 쓰러짐 같은 상황을 만들 때 쓴다. */
    BattlePlayer player(String nickname) {
        return findPlayer(nickname).orElseThrow();
    }

    /** 시험에서 몬스터 HP를 맞출 때 쓴다. */
    Monster monster() {
        return monster;
    }

    private Optional<BattlePlayer> findPlayer(String nickname) {
        return players.stream().filter(player -> player.nickname().equals(nickname)).findFirst();
    }

    private Optional<BattleResult> rejectUnlessTurnOf(String nickname) {
        if (result != BattleOutcome.ONGOING) {
            return Optional.of(new BattleResult.Rejected(RejectCode.BATTLE_OVER));
        }
        if (currentTurn().filter(nickname::equals).isEmpty()) {
            return Optional.of(new BattleResult.Rejected(RejectCode.NOT_YOUR_TURN));
        }
        return Optional.empty();
    }

    /** 카드 대상 종류에 맞는 플레이어 목록. 대상이 맞지 않으면 빈 값. 몬스터 대상 카드는 빈 목록을 돌려준다. */
    private Optional<List<BattlePlayer>> findTargets(TargetKind kind, BattlePlayer user, String target) {
        return switch (kind) {
            case MONSTER -> target == null || target.equals(BattleEntries.MONSTER_TARGET)
                    ? Optional.of(List.of())
                    : Optional.empty();
            case ALLY -> players.stream()
                    .filter(player -> player.isAlive() && player.nickname().equals(target))
                    .findFirst()
                    .map(List::of);
            case ALL_ALLIES -> target == null
                    ? Optional.of(players.stream().filter(BattlePlayer::isAlive).toList())
                    : Optional.empty();
            case SELF -> target == null ? Optional.of(List.of(user)) : Optional.empty();
        };
    }

    private BattleResult finishTurn(List<Message> logs) {
        BattlePlayer previous = players.get(turn);
        previous.endTurn();
        int next = firstAliveFrom(turn + 1);
        if (next == NO_TURN) {
            runMonsterTurn(logs);
        } else {
            beginPlayerTurn(next);
        }
        return result == BattleOutcome.ONGOING
                ? accepted(logs, previous, players.get(turn))
                : accepted(logs, previous);
    }

    /** 예고한 행동을 한다. 전투가 끝나지 않았으면 다음 라운드를 연다. */
    private void runMonsterTurn(List<Message> logs) {
        beginTurn(MONSTER_TURN);
        monster.setShield(0);
        MonsterAction action = monster.intent();
        List<BattleEntries.EffectEntry> effects = new ArrayList<>();
        List<BattlePlayer> alive = players.stream().filter(BattlePlayer::isAlive).toList();
        // 행동 정의(MonsterAction)의 효과를 적힌 순서대로: 한 명 피해, 모두 피해, 보호막, 다음 공격 강화
        if (action.damageOne() > 0) {
            // 예고한 대상을 친다. 예고 뒤 대상이 싸울 수 없게 됐으면(시험 등) 그때 다시 고른다.
            BattlePlayer target = intentTarget != null && intentTarget.isAlive()
                    ? intentTarget : alive.get(random.nextInt(alive.size()));
            monsterAttack(List.of(target), action.damageOne(), effects);
        }
        if (action.damageAll() > 0) {
            monsterAttack(alive, action.damageAll(), effects);
        }
        if (action.shield() > 0) {
            monster.setShield(action.shield());
            effects.add(new BattleEntries.EffectEntry(monster.logName(), "SHIELD", action.shield()));
        }
        if (action.buff() > 0) {
            monster.setBuff(action.buff());
            effects.add(new BattleEntries.EffectEntry(monster.logName(), "BUFF", action.buff()));
        }
        logs.add(Message.battleLog(monster.logName(), action.name(), effects));
        statistics.blocked(effects);
        monster.advancePattern();
        intentTarget = null; // 새 예고의 대상은 settle이 고른다
        settle(logs);
        if (result == BattleOutcome.ONGOING) {
            round += 1;
            clearAllyShields();
            applyRoundStartPassives();
            beginPlayerTurn(firstAliveFrom(0));
        }
    }

    /** 021: 라운드 시작 패시브(치이카와 보호막). 시작 보호막(유물)과 합산된다. */
    private void applyRoundStartPassives() {
        for (BattlePlayer player : players) {
            player.applyRoundStartPassive();
        }
    }

    /** 몬스터 행동을 다 받은 뒤 다음 라운드로 넘어갈 때만 아군 보호막을 비운다. */
    private void clearAllyShields() {
        for (BattlePlayer player : players) {
            player.setShield(0);
        }
    }

    /** 몬스터 강화는 공격 한 번에 쓰이고 사라진다. 대상이 여럿이면 모두에게 같은 값을 더한다. */
    private void monsterAttack(List<BattlePlayer> targets, int baseDamage, List<BattleEntries.EffectEntry> effects) {
        int damage = baseDamage + monster.buff();
        monster.setBuff(0);
        for (BattlePlayer target : targets) {
            EffectResolver.hit(target, damage, effects);
        }
    }

    /** HP 0인 사람을 쓰러뜨리고 승패를 정한다. 카드 효과, 몬스터 행동, 나가기 뒤마다 부른다. */
    private void settle(List<Message> logs) {
        for (BattlePlayer player : players) {
            if (player.isAlive() && player.hp() == 0) {
                player.markDown();
                statistics.down(player.nickname());
                logs.add(Message.battleLog(player.nickname(), DOWN_ACTION, List.of()));
            }
        }
        if (monster.hp() == 0) {
            finishBattle(BattleOutcome.VICTORY);
        } else if (firstAliveFrom(0) == NO_TURN) {
            finishBattle(BattleOutcome.DEFEAT);
        } else {
            int phaseBefore = monster.phase();
            monster.updatePhase();
            refreshIntentTarget(monster.phase() != phaseBefore);
        }
    }

    /**
     * 한 명 공격 예고의 대상을 맞춘다. 대상은 한 번 정하면 그대로 두고, 대상이 쓰러지거나 나갔을 때,
     * 새 예고가 나왔을 때(대상이 비어 있음), 페이즈가 바뀌어 예고가 달라졌을 때(force)만 다시 고른다.
     */
    private void refreshIntentTarget(boolean force) {
        if (round == 0 || result != BattleOutcome.ONGOING || monster.intent().damageOne() == 0) {
            intentTarget = null;
            return;
        }
        if (!force && intentTarget != null && intentTarget.isAlive()) {
            return;
        }
        List<BattlePlayer> alive = players.stream().filter(BattlePlayer::isAlive).toList();
        intentTarget = alive.isEmpty() ? null : alive.get(random.nextInt(alive.size()));
    }

    /** 차례 번호가 바뀌므로 GameLoop가 타이머를 멈추고, 이미 큐에 들어간 시간 초과도 무시된다. */
    private void finishBattle(BattleOutcome outcome) {
        result = outcome;
        intentTarget = null;
        beginTurn(NO_TURN);
    }

    private void beginPlayerTurn(int index) {
        beginTurn(index);
        var player = players.get(index);
        player.startTurn();
    }

    private void beginTurn(int nextTurn) {
        turn = nextTurn;
        turnSeq += 1;
    }

    /** from부터 끝까지에서 처음 살아 있는 플레이어의 인덱스. 없으면 NO_TURN. */
    private int firstAliveFrom(int from) {
        for (int i = from; i < players.size(); i++) {
            if (players.get(i).isAlive()) {
                return i;
            }
        }
        return NO_TURN;
    }

    /**
     * 처리 결과를 만든다. 남은 시간은 GameLoop만 알기 때문에, 여기서는 BATTLE_STATE에 제한 시간을 넣고
     * GameLoop가 보내기 직전에 실제 남은 시간으로 다시 만든다.
     *
     * @param handOwners 손패가 바뀐 사람 (보낼 순서대로)
     */
    private BattleResult accepted(List<Message> logs, BattlePlayer... handOwners) {
        Map<String, Message> hands = new LinkedHashMap<>();
        for (BattlePlayer owner : handOwners) {
            hands.put(owner.nickname(), Message.hand(owner.handCards()));
        }
        List<Message> toAll = new ArrayList<>();
        toAll.add(snapshot(TURN_LIMIT_MS));
        if (result != BattleOutcome.ONGOING) {
            toAll.add(Message.battleEnd(result.name()));
        }
        return new BattleResult.Accepted(logs, toAll, hands);
    }

    private boolean isPlayerTurn() {
        return turn >= 0;
    }

    private String turnKey() {
        return switch (turn) {
            case NO_TURN -> "";
            case MONSTER_TURN -> BattleEntries.MONSTER_TARGET;
            default -> players.get(turn).nickname();
        };
    }
}
