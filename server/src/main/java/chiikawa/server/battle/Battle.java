package chiikawa.server.battle;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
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
    public static final long TURN_LIMIT_MS = 60000;

    /** 시작 전이거나 끝나서 아무도 행동하지 않는 상태. */
    private static final int NO_TURN = -2;
    private static final int MONSTER_TURN = -1;
    private static final String TIMEOUT_ACTION = "TIMEOUT";

    private final List<BattlePlayer> players;
    private final Monster monster;
    private final Random random;
    private int round;
    /** 지금 차례인 플레이어의 인덱스, 또는 MONSTER_TURN, NO_TURN. */
    private int turn = NO_TURN;
    private long turnSeq;
    private BattleOutcome result = BattleOutcome.ONGOING;
    private int nextCardId = 1;

    /**
     * @param roomPlayers 방 플레이어 (들어온 순서, 1~3명, 모두 캐릭터를 고른 상태)
     * @param random      덱 섞기와 몬스터 대상 고르기에 쓴다
     */
    public Battle(List<PlayerEntry> roomPlayers, Random random) {
        if (roomPlayers.isEmpty() || roomPlayers.size() > Protocol.MAX_PLAYERS) {
            throw new IllegalArgumentException("인원이 올바르지 않습니다: " + roomPlayers.size());
        }
        for (PlayerEntry entry : roomPlayers) {
            if (entry.character() == null) {
                throw new IllegalArgumentException("캐릭터를 고르지 않았습니다: " + entry.nickname());
            }
        }
        this.random = random;
        List<BattlePlayer> created = new ArrayList<>();
        for (PlayerEntry entry : roomPlayers) {
            created.add(new BattlePlayer(entry.nickname(), entry.character(), startingPile(entry.character())));
        }
        this.players = List.copyOf(created);
        this.monster = Monster.forPlayers(players.size());
    }

    /** 지금 차례인 플레이어의 닉네임. 몬스터 차례이거나 시작 전·끝난 뒤면 빈 값. */
    public Optional<String> currentTurn() {
        return isPlayerTurn() ? Optional.of(players.get(turn).nickname()) : Optional.empty();
    }

    /** 차례가 바뀔 때마다 1 늘어나는 번호. 지난 턴의 시간 초과를 가려낼 때 쓴다. */
    public long turnSeq() {
        return turnSeq;
    }

    /** @param timeLeftMs 플레이어 차례의 남은 시간. 플레이어 차례가 아니면 무시하고 0을 보낸다 */
    public Message snapshot(long timeLeftMs) {
        return Message.battleState(round, turnKey(), isPlayerTurn() ? timeLeftMs : 0, result.name(),
                monster.toEntry(), players.stream().map(BattlePlayer::toEntry).toList());
    }

    /** 전투 시작. 한 번만 부른다. */
    public BattleResult start() {
        if (round != 0) {
            throw new IllegalStateException("이미 시작했습니다");
        }
        round = 1;
        beginPlayerTurn(firstAliveFrom(0));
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
        Optional<Card> card = user.pile().findInHand(cardId);
        if (card.isEmpty()) {
            return new BattleResult.Rejected(RejectCode.CARD_NOT_IN_HAND);
        }
        CardKind kind = card.get().kind();
        if (user.energy() < kind.cost()) {
            return new BattleResult.Rejected(RejectCode.NOT_ENOUGH_ENERGY);
        }
        Optional<List<BattlePlayer>> targets = findTargets(kind.target(), user, target);
        if (targets.isEmpty()) {
            return new BattleResult.Rejected(RejectCode.TARGET_INVALID);
        }

        user.setEnergy(user.energy() - kind.cost());
        List<BattleEntries.EffectEntry> effects = EffectResolver.resolve(kind, user, targets.get(), monster);
        user.pile().discard(card.get());
        return accepted(List.of(Message.battleLog(user.nickname(), kind.name(), effects)), user);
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

    /** 연결 끊김 또는 나가기. T042에서 채운다. */
    public BattleResult leave(String nickname) {
        throw new UnsupportedOperationException("T042");
    }

    /** 시험에서 쓰러짐 같은 상황을 만들 때 쓴다. */
    BattlePlayer player(String nickname) {
        return players.stream()
                .filter(player -> player.nickname().equals(nickname))
                .findFirst()
                .orElseThrow();
    }

    private CardPile startingPile(Character character) {
        List<Card> cards = new ArrayList<>();
        for (CardKind kind : StartingDecks.of(character)) {
            cards.add(new Card("c" + nextCardId, kind));
            nextCardId += 1;
        }
        return new CardPile(cards, random);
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
        return accepted(logs, previous, players.get(turn));
    }

    /** 지금은 행동 기록만 남기고 아무 효과도 내지 않는다. 실제 행동은 T040에서 채운다. */
    private void runMonsterTurn(List<Message> logs) {
        beginTurn(MONSTER_TURN);
        logs.add(Message.battleLog(BattleEntries.MONSTER_TARGET, monster.intent().name(), List.of()));
        round += 1;
        beginPlayerTurn(firstAliveFrom(0));
    }

    private void beginPlayerTurn(int index) {
        beginTurn(index);
        players.get(index).startTurn();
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
        return new BattleResult.Accepted(logs, List.of(snapshot(TURN_LIMIT_MS)), hands);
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
