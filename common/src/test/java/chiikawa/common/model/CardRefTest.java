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
    void 두_번_강화하면_v3에_도달한다() {
        CardRef card = CardRef.of(CardKind.GUARD);
        assertEquals(new CardRef(CardKind.GUARD, true), card.upgrade());
        CardRef max = card.upgrade().upgrade();
        assertEquals(3, max.level());
        assertEquals("막기 v3", max.displayName());
        assertEquals("보호막 12", max.description());
        assertFalse(max.canUpgrade());
        assertThrows(IllegalStateException.class, max::upgrade);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "+", "KONG+++", "kong", "NOPE", "KONG +", " KONG"})
    void 형식이_틀리면_거절한다(String text) {
        assertThrows(IllegalArgumentException.class, () -> CardRef.parse(text));
    }

    @Test
    void null은_거절한다() {
        assertThrows(IllegalArgumentException.class, () -> CardRef.parse(null));
        assertThrows(NullPointerException.class, () -> new CardRef(null, false));
    }

    @Test
    void 모든_카드를_세_단계에서_되읽을_수_있다() {
        for (CardKind kind : CardKind.values()) {
            for (int level = 1; level <= CardRef.MAX_LEVEL; level++) {
                CardRef card = new CardRef(kind, level);
                assertEquals(card, CardRef.parse(card.key()));
                assertTrue(card.key().matches("[A-Z_]+\\+{0,2}"));
            }
        }
    }

    @Test
    void v3에서도_연타_횟수와_자해_HP는_그대로다() {
        var combo = CardRef.parse("COMBO++");
        assertEquals(5, combo.effects().getFirst().amount());
        assertEquals(2, combo.effects().getFirst().hits());
        assertEquals("피해 5 × 2번", combo.description());
        var ura = CardRef.parse("URA++");
        assertEquals("기력 +3, 자신 HP 2 잃음", ura.description());
        assertEquals(2, ura.effects().getLast().amount());
    }
}
