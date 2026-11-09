package chiikawa.common.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CardRefTest {

    @Test
    void 강화_안_된_카드는_종류_키로_읽고_쓴다() {
        CardRef card = CardRef.parse("KONG");
        assertEquals(CardKind.KONG, card.kind());
        assertFalse(card.upgraded());
        assertEquals("KONG", card.key());
        assertEquals("KONG", card.toString());
        assertEquals("콩", card.displayName());
    }

    @Test
    void 강화된_카드는_뒤에_더하기를_붙인다() {
        CardRef card = CardRef.parse("KONG+");
        assertEquals(new CardRef(CardKind.KONG, true), card);
        assertEquals("KONG+", card.key());
        assertEquals("콩+", card.displayName());
        assertEquals("피해 8", card.description());
        assertEquals(8, card.effects().getFirst().amount());
        assertEquals(1, card.cost());
        assertEquals(TargetKind.MONSTER, card.target());
    }

    @Test
    void 강화하면_강화된_카드가_되고_다시_강화할_수_없다() {
        CardRef card = CardRef.of(CardKind.GUARD);
        assertEquals(new CardRef(CardKind.GUARD, true), card.upgrade());
        assertThrows(IllegalStateException.class, () -> card.upgrade().upgrade());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "+", "KONG++", "kong", "NOPE", "KONG +", " KONG"})
    void 형식이_틀리면_거절한다(String text) {
        assertThrows(IllegalArgumentException.class, () -> CardRef.parse(text));
    }

    @Test
    void null은_거절한다() {
        assertThrows(IllegalArgumentException.class, () -> CardRef.parse(null));
        assertThrows(NullPointerException.class, () -> new CardRef(null, false));
    }

    @Test
    void 모든_카드를_강화_여부와_함께_되읽을_수_있다() {
        for (CardKind kind : CardKind.values()) {
            for (boolean upgraded : new boolean[] {false, true}) {
                CardRef card = new CardRef(kind, upgraded);
                assertEquals(card, CardRef.parse(card.key()));
                assertTrue(card.key().matches("[A-Z_]+\\+?"));
            }
        }
    }
}
