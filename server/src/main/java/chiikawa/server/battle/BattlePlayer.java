package chiikawa.server.battle;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.List;

/** 전투 중 플레이어 한 명의 상태. 규칙은 Battle이 처리하고 여기서는 값의 범위만 지킨다. */
final class BattlePlayer extends Combatant {

    /** 팀 구조로 DOWN에서 ALIVE로 돌아갈 수 있다. LEFT는 복귀할 수 없다. */
    enum State {
        ALIVE,
        DOWN,
        LEFT
    }

    private static final int ENERGY_PER_TURN = 3;
    private static final int CARDS_PER_TURN = 5;
    /** 017: 카드 효과로 한 차례에 더 뽑을 수 있는 최대 장수 (무한 뽑기 방지). */
    static final int MAX_EXTRA_DRAWS_PER_TURN = 4;

    private final String nickname;
    private final Character character;
    private final CardPile pile;
    private int buffTurnsLeft;
    private int energy;
    /** 017: 다음 공격 카드에 한 번 더하는 피해. 공격 카드를 쓰면 0이 된다. */
    private int nextAttackBonus;
    /** 017: 다음 차례 시작에 더 받는 기력. */
    private int pendingEnergy;
    private int extraDrawsThisTurn;
    private State state = State.ALIVE;

    BattlePlayer(String nickname, Character character, CardPile pile) {
        this(nickname, character, character.maxHp(), character.maxHp(), pile);
    }

    /** 004: 지난 전투의 HP로 시작한다. */
    BattlePlayer(String nickname, Character character, int hp, int maxHp, CardPile pile) {
        super(maxHp);
        setHp(hp);
        this.nickname = nickname;
        this.character = character;
        this.pile = pile;
    }

    Character character() {
        return character;
    }

    String nickname() {
        return nickname;
    }

    @Override
    String logName() {
        return nickname;
    }

    int buffTurnsLeft() {
        return buffTurnsLeft;
    }

    void setBuffTurnsLeft(int buffTurnsLeft) {
        this.buffTurnsLeft = Math.max(0, buffTurnsLeft);
    }

    int energy() {
        return energy;
    }

    void setEnergy(int energy) {
        this.energy = Math.max(0, energy);
    }

    int nextAttackBonus() {
        return nextAttackBonus;
    }

    void setNextAttackBonus(int bonus) {
        this.nextAttackBonus = Math.max(0, bonus);
    }

    int pendingEnergy() {
        return pendingEnergy;
    }

    void addPendingEnergy(int amount) {
        this.pendingEnergy = Math.max(0, pendingEnergy + amount);
    }

    /** 카드 효과로 뽑기. 이번 차례 한도를 넘는 만큼은 뽑지 않는다. @return 실제로 뽑은 장수 */
    int drawExtra(int count) {
        int allowed = Math.min(count, MAX_EXTRA_DRAWS_PER_TURN - extraDrawsThisTurn);
        if (allowed <= 0) {
            return 0;
        }
        int before = pile.hand().size();
        pile.draw(allowed);
        int drawn = pile.hand().size() - before;
        extraDrawsThisTurn += drawn;
        return drawn;
    }

    State state() {
        return state;
    }

    void markDown() {
        if (state == State.ALIVE) {
            state = State.DOWN;
        }
    }

    void revive(int hp) {
        if (state != State.DOWN) throw new IllegalStateException("쓰러진 동료만 구조할 수 있습니다");
        setHp(hp);
        setShield(0);
        setBuff(0);
        buffTurnsLeft = 0;
        nextAttackBonus = 0;
        state = State.ALIVE;
    }

    void markLeft() {
        state = State.LEFT;
    }

    CardPile pile() {
        return pile;
    }

    /**
     * 내 차례 시작: 기력을 채우고 카드를 뽑는다. 보호막은 건드리지 않는다.
     * 앞 차례 동료가 걸어 준 보호막이 몬스터 행동까지 남아야 하므로, 보호막은 Battle이 라운드 사이에 비운다.
     * 017: 지난 차례에 받은 "다음 턴 기력"을 여기서 더한다.
     */
    void startTurn() {
        energy = ENERGY_PER_TURN + pendingEnergy;
        pendingEnergy = 0;
        extraDrawsThisTurn = 0;
        pile.draw(CARDS_PER_TURN);
    }

    /** 내 차례 끝: 손패를 버리고 남은 기력을 없앤다. 강화는 정해진 횟수가 지나면 사라진다. */
    void endTurn() {
        pile.discardHand();
        energy = 0;
        if (buff() > 0) {
            buffTurnsLeft = Math.max(0, buffTurnsLeft - 1);
            if (buffTurnsLeft == 0) {
                setBuff(0);
            }
        }
    }

    boolean isAlive() {
        return state == State.ALIVE;
    }

    List<HandCard> handCards() {
        return pile.hand().stream().map(card -> new HandCard(card.id(), card.card())).toList();
    }

    BattlePlayerEntry toEntry() {
        return new BattlePlayerEntry(nickname, character, hp(), maxHp(), shield(), buff() + nextAttackBonus, energy,
                pile.hand().size(), pile.deckSize(), pile.discardSize(), state.name());
    }
}
