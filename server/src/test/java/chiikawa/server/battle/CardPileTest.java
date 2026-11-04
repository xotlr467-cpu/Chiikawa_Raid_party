package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class CardPileTest {

    private static final long SEED = 7L;

    private static List<Card> cards(int count) {
        List<Card> cards = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            cards.add(new Card("c" + i, CardKind.KONG));
        }
        return cards;
    }

    private static CardPile pile(int count) {
        return new CardPile(cards(count), new Random(SEED));
    }

    private static void assertSizes(CardPile pile, int deck, int hand, int discard) {
        assertEquals(deck, pile.deckSize(), "덱");
        assertEquals(hand, pile.hand().size(), "손패");
        assertEquals(discard, pile.discardSize(), "버린 더미");
    }

    @Test
    void allCardsStartInDeck() {
        assertSizes(pile(10), 10, 0, 0);
    }

    @Test
    void drawMovesCardsFromDeckToHand() {
        CardPile pile = pile(10);

        pile.draw(5);

        assertSizes(pile, 5, 5, 0);
    }

    @Test
    void deckIsShuffledAtStart() {
        CardPile pile = pile(10);

        pile.draw(10);

        assertTrue(!pile.hand().equals(cards(10)), "처음 순서 그대로면 안 된다");
        assertEquals(java.util.Set.copyOf(cards(10)), java.util.Set.copyOf(pile.hand()));
    }

    @Test
    void shortDeckDrawsRemainingCardsThenReshufflesDiscard() {
        CardPile expected = pile(5);
        expected.draw(5);
        CardPile pile = pile(5);
        pile.draw(2);
        pile.discardHand();
        assertSizes(pile, 3, 0, 2);

        pile.draw(5);

        assertSizes(pile, 0, 5, 0);
        assertEquals(expected.hand().subList(2, 5), pile.hand().subList(0, 3), "남은 덱을 먼저 뽑는다");
        assertEquals(java.util.Set.copyOf(expected.hand().subList(0, 2)),
                java.util.Set.copyOf(pile.hand().subList(3, 5)));
    }

    @Test
    void drawsOnlyWhatExistsWhenDeckAndDiscardRunOut() {
        CardPile pile = pile(3);

        pile.draw(5);
        assertSizes(pile, 0, 3, 0);

        pile.draw(5);
        assertSizes(pile, 0, 3, 0);
    }

    @Test
    void discardHandMovesWholeHand() {
        CardPile pile = pile(10);
        pile.draw(5);

        pile.discardHand();

        assertSizes(pile, 5, 0, 5);
    }

    @Test
    void discardMovesOneCardFromHand() {
        CardPile pile = pile(10);
        pile.draw(5);
        Card card = pile.hand().get(2);

        pile.discard(card);

        assertSizes(pile, 5, 4, 1);
        assertTrue(!pile.hand().contains(card));
    }

    @Test
    void discardOfCardNotInHandIsAProgrammingError() {
        CardPile pile = pile(3);

        assertThrows(IllegalArgumentException.class, () -> pile.discard(new Card("c1", CardKind.KONG)));
    }

    @Test
    void findsCardInHandById() {
        CardPile pile = pile(10);
        pile.draw(5);
        Card card = pile.hand().get(0);

        assertEquals(card, pile.findInHand(card.id()).orElseThrow());
        assertTrue(pile.findInHand("없는번호").isEmpty());
    }

    @Test
    void handViewCannotChangePile() {
        CardPile pile = pile(3);
        pile.draw(1);

        assertThrows(UnsupportedOperationException.class, () -> pile.hand().clear());
    }

    @Test
    void sameSeedGivesSameOrder() {
        CardPile first = pile(10);
        CardPile second = pile(10);
        for (CardPile pile : List.of(first, second)) {
            pile.draw(5);
            pile.discardHand();
            pile.draw(5);
            pile.discardHand();
            pile.draw(5);
        }

        assertEquals(first.hand(), second.hand());
    }

    private static Map<CardKind, Long> count(Character character) {
        return StartingDecks.of(character).stream()
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }

    @Test
    void startingDecksMatchSpecTable() {
        assertEquals(Map.of(CardKind.KONG, 3L, CardKind.GUARD, 4L, CardKind.CHEER, 2L, CardKind.GUARD_ALL, 1L),
                count(Character.CHIIKAWA));
        assertEquals(Map.of(CardKind.HIT, 4L, CardKind.CROUCH, 3L, CardKind.BOOST, 2L, CardKind.HALF_HALF, 1L),
                count(Character.HACHIWARE));
        assertEquals(Map.of(CardKind.COMBO, 4L, CardKind.SCRATCH, 2L, CardKind.DODGE, 2L, CardKind.FLURRY, 1L,
                CardKind.URA, 1L), count(Character.USAGI));
    }

    @Test
    void everyStartingDeckHasTenCards() {
        for (Character character : Character.values()) {
            assertEquals(10, StartingDecks.of(character).size(), character.name());
        }
    }
}
