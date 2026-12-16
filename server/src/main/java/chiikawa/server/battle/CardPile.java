package chiikawa.server.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/** 플레이어 한 명의 덱·손패·버린 더미. 만들 때 덱을 섞는다. */
final class CardPile {

    private final Random random;
    private final List<Card> deck;
    private final List<Card> hand = new ArrayList<>();
    private final List<Card> discard = new ArrayList<>();
    private final List<Card> exhausted = new ArrayList<>();

    CardPile(List<Card> cards, Random random) {
        this.random = random;
        this.deck = new ArrayList<>(cards);
        Collections.shuffle(deck, random);
    }

    /** 덱이 모자라면 남은 것을 뽑고 버린 더미를 섞어 나머지를 뽑는다. 둘 다 비면 있는 만큼만 뽑는다. */
    void draw(int count) {
        for (int i = 0; i < count; i++) {
            if (deck.isEmpty()) {
                deck.addAll(discard);
                discard.clear();
                Collections.shuffle(deck, random);
            }
            if (deck.isEmpty()) {
                return;
            }
            hand.add(deck.remove(0));
        }
    }

    void discardHand() {
        discard.addAll(hand);
        hand.clear();
    }

    /** 손패의 카드 한 장을 버린 더미로 보낸다. */
    void discard(Card card) {
        if (!hand.remove(card)) {
            throw new IllegalArgumentException("손패에 없는 카드: " + card.id());
        }
        discard.add(card);
    }

    /** 017: 손패의 카드 한 장을 이번 전투에서 없앤다 (소멸). 덱·버린 더미로 돌아오지 않는다. */
    void exhaust(Card card) {
        if (!hand.remove(card)) {
            throw new IllegalArgumentException("손패에 없는 카드: " + card.id());
        }
        exhausted.add(card);
    }

    int exhaustedSize() {
        return exhausted.size();
    }

    Optional<Card> findInHand(String id) {
        return hand.stream().filter(card -> card.id().equals(id)).findFirst();
    }

    List<Card> hand() {
        return List.copyOf(hand);
    }

    int deckSize() {
        return deck.size();
    }

    int discardSize() {
        return discard.size();
    }
}
