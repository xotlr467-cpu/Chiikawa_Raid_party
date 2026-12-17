package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ChoiceTextTest {
    private static final CardRef GUARD = CardRef.of(CardKind.GUARD);
    private static final CardRef GUARD_1 = GUARD.upgrade();
    private static final CardRef GUARD_2 = GUARD_1.upgrade();

    @Test
    void 선택지_이름은_내부_id_대신_자연스러운_번호를_쓴다() {
        assertEquals("7번 · 막기 +1", ChoiceText.title("c7", GUARD_1));
        assertEquals("선택 2번 · 막기", ChoiceText.title("r2", GUARD));
    }

    @Test
    void 기력과_가격은_이름과_다른_줄이다() {
        assertEquals("기력 1", ChoiceText.meta(GUARD, Optional.empty()));
        assertEquals("기력 1 · 15골드", ChoiceText.meta(GUARD, Optional.of(15)));
        assertFalse(ChoiceText.title("r1", GUARD).contains("기력"));
    }

    @Test
    void 강화는_지금과_다음을_두_줄로_비교한다() {
        assertEquals("지금 기본: " + GUARD.description() + "\n다음 강화 +1: 보호막 9", ChoiceText.upgrade(GUARD));
        assertEquals("지금 강화 +1: 보호막 9\n다음 최대 강화 +2: 보호막 12", ChoiceText.upgrade(GUARD_1));
        assertEquals("지금 최대 강화 +2: 보호막 12", ChoiceText.upgrade(GUARD_2));
        assertEquals(GUARD.description(), ChoiceText.body(GUARD, false));
    }

    @Test
    void 연타의_곱셈_기호는_x로_보인다() {
        var combo = CardRef.parse("COMBO++");
        assertEquals("피해 5 x 2번", ChoiceText.body(combo, false));
    }

    @Test
    void 손패_강화_배지는_이름과_따로다() {
        assertEquals(Optional.empty(), ChoiceText.badge(GUARD));
        assertEquals(Optional.of("+1"), ChoiceText.badge(GUARD_1));
        assertEquals(Optional.of("+2(최대)"), ChoiceText.badge(GUARD_2));
    }

    @Test
    void 손패_낭독과_툴팁에_cN_vN이_없다() {
        var choice = new CardChoice("c7", GUARD_2, false, true, 0);
        String spoken = ChoiceText.handAccessible(choice);
        String tip = ChoiceText.handTooltip(choice);
        assertTrue(spoken.startsWith("7번 막기 최대 강화 +2"), spoken);
        assertTrue(tip.startsWith("막기 최대 강화 +2 · 기력 1"), tip);
        for (String text : new String[] {spoken, tip}) {
            assertFalse(text.matches("(?s).*\\b[cv]\\d+\\b.*"), text);
        }
    }

    @Test
    void 공격_카드_툴팁은_예상_피해를_다음_줄에_보인다() {
        var choice = new CardChoice("c1", CardRef.of(CardKind.KONG), false, true, 0);
        assertTrue(ChoiceText.handTooltip(choice).contains("\n예상 피해 "));
        assertTrue(ChoiceText.handAccessible(choice).startsWith("1번 콩 기력 1"));
    }

    @Test
    void 상점_제거_메뉴도_번호로_읽는다() {
        assertEquals("3번 · 막기 +1 · 보호막 9", ChoiceText.removeItem("c3", GUARD_1));
    }
}
