package chiikawa.server.battle;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.List;

/** 전투 중 플레이어 한 명의 상태. 규칙은 Battle이 처리하고 여기서는 값의 범위만 지킨다. */
final class BattlePlayer {

    /** DOWN·LEFT는 ALIVE로 되돌아가지 않는다. 쓰러진 뒤 끊기면 LEFT로 바뀌지만 그 반대는 없다. */
    enum State {
        ALIVE,
        DOWN,
        LEFT
    }

    private static final int ENERGY_PER_TURN = 3;
    private static final int CARDS_PER_TURN = 5;

    private final String nickname;
    private final Character character;
    private final int maxHp;
    private final CardPile pile;
    private int hp;
    private int shield;
    private int buff;
    private int buffTurnsLeft;
    private int energy;
    private State state = State.ALIVE;

    BattlePlayer(String nickname, Character character, CardPile pile) {
        this.nickname = nickname;
        this.character = character;
        this.pile = pile;
        this.maxHp = character.maxHp();
        this.hp = maxHp;
    }

    String nickname() {
        return nickname;
    }

    int maxHp() {
        return maxHp;
    }

    int hp() {
        return hp;
    }

    void setHp(int hp) {
        this.hp = Math.clamp(hp, 0, maxHp);
    }

    int shield() {
        return shield;
    }

    void setShield(int shield) {
        this.shield = Math.max(0, shield);
    }

    int buff() {
        return buff;
    }

    void setBuff(int buff) {
        this.buff = Math.max(0, buff);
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

    State state() {
        return state;
    }

    void markDown() {
        if (state == State.ALIVE) {
            state = State.DOWN;
        }
    }

    void markLeft() {
        state = State.LEFT;
    }

    CardPile pile() {
        return pile;
    }

    /** 내 차례 시작: 기력을 채우고 보호막을 없앤 뒤 카드를 뽑는다. */
    void startTurn() {
        energy = ENERGY_PER_TURN;
        shield = 0;
        pile.draw(CARDS_PER_TURN);
    }

    /** 내 차례 끝: 손패를 버리고 남은 기력을 없앤다. 강화는 정해진 횟수가 지나면 사라진다. */
    void endTurn() {
        pile.discardHand();
        energy = 0;
        if (buff > 0) {
            buffTurnsLeft = Math.max(0, buffTurnsLeft - 1);
            if (buffTurnsLeft == 0) {
                buff = 0;
            }
        }
    }

    boolean isAlive() {
        return state == State.ALIVE;
    }

    List<HandCard> handCards() {
        return pile.hand().stream().map(card -> new HandCard(card.id(), card.kind())).toList();
    }

    BattlePlayerEntry toEntry() {
        return new BattlePlayerEntry(nickname, character, hp, maxHp, shield, buff, energy,
                pile.hand().size(), pile.deckSize(), pile.discardSize(), state.name());
    }
}
