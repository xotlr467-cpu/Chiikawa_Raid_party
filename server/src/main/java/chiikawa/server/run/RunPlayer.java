package chiikawa.server.run;

import chiikawa.common.model.Character;
import chiikawa.server.battle.Card;
import chiikawa.server.battle.Seat;
import java.util.ArrayList;
import java.util.List;

/** 판 동안의 플레이어 한 명 (004 data-model 5번). 규칙은 Run이 처리하고 여기서는 값만 지킨다. */
final class RunPlayer {

    private final String nickname;
    private final Character character;
    private int maxHp;
    private final List<Card> deck;
    private int hp;
    private boolean connected = true;
    /** 014: 개인 골드. 판마다 0에서 시작한다. */
    private int gold;

    RunPlayer(String nickname, Character character, List<Card> deck) {
        this.nickname = nickname;
        this.character = character;
        this.maxHp = character.maxHp();
        this.hp = maxHp;
        this.deck = new ArrayList<>(deck);
    }

    String nickname() {
        return nickname;
    }

    Character character() {
        return character;
    }

    int hp() {
        return hp;
    }

    int maxHp() {
        return maxHp;
    }

    void setHp(int hp) {
        this.hp = Math.clamp(hp, 0, maxHp);
    }

    int gold() {
        return gold;
    }

    void addGold(int amount) {
        if (amount < 0) throw new IllegalArgumentException("골드가 올바르지 않습니다: " + amount);
        gold += amount;
    }

    /** 잔액보다 많이 쓸 수 없다. 확인은 Run이 먼저 한다. */
    void spendGold(int amount) {
        if (amount < 0 || amount > gold) throw new IllegalArgumentException("골드가 부족합니다: " + amount);
        gold -= amount;
    }

    /** 팀 유물로 최대 HP가 늘어난다. 지금 HP는 그대로 둔다. */
    void raiseMaxHp(int amount) {
        maxHp += amount;
    }

    boolean connected() {
        return connected;
    }

    /** 끊긴 사람은 돌아오지 않는다. */
    void disconnect() {
        connected = false;
    }

    List<Card> deck() {
        return List.copyOf(deck);
    }

    void addCard(Card card) {
        deck.add(card);
    }

    void removeCard(String id) {
        if (!deck.removeIf(card -> card.id().equals(id))) {
            throw new IllegalArgumentException("덱에 없는 카드: " + id);
        }
    }

    /** 같은 번호의 카드를 바꾼다 (강화). */
    void replaceCard(Card card) {
        for (int i = 0; i < deck.size(); i++) {
            if (deck.get(i).id().equals(card.id())) {
                deck.set(i, card);
                return;
            }
        }
        throw new IllegalArgumentException("덱에 없는 카드: " + card.id());
    }

    Seat toSeat() {
        return new Seat(nickname, character, hp, maxHp, deck, connected);
    }
}
