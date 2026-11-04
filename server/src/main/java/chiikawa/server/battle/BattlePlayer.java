package chiikawa.server.battle;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.ArrayList;
import java.util.List;

/** 전투 중 플레이어 한 명의 상태. 규칙은 Battle이 처리하고 여기서는 값의 범위만 지킨다. */
final class BattlePlayer {

    /** DOWN·LEFT는 ALIVE로 되돌아가지 않는다. 쓰러진 뒤 끊기면 LEFT로 바뀌지만 그 반대는 없다. */
    enum State {
        ALIVE,
        DOWN,
        LEFT
    }

    private final String nickname;
    private final Character character;
    private final int maxHp;
    private final List<Card> deck = new ArrayList<>();
    private final List<Card> hand = new ArrayList<>();
    private final List<Card> discard = new ArrayList<>();
    private int hp;
    private int shield;
    private int buff;
    private int buffTurnsLeft;
    private int energy;
    private State state = State.ALIVE;

    BattlePlayer(String nickname, Character character) {
        this.nickname = nickname;
        this.character = character;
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

    boolean isAlive() {
        return state == State.ALIVE;
    }

    List<HandCard> handCards() {
        return hand.stream().map(card -> new HandCard(card.id(), card.kind())).toList();
    }

    BattlePlayerEntry toEntry() {
        return new BattlePlayerEntry(nickname, character, hp, maxHp, shield, buff, energy,
                hand.size(), deck.size(), discard.size(), state.name());
    }
}
