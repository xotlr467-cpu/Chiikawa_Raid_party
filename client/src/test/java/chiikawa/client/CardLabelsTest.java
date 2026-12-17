package chiikawa.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CardLabelsTest {

    @Test
    void 덱_카드_id는_번호로_읽는다() {
        assertEquals("7번", CardLabels.number("c7"));
        assertEquals("12번", CardLabels.number("c12"));
    }

    @Test
    void 보상_선택지_id는_선택_번호로_읽는다() {
        assertEquals("선택 2번", CardLabels.number("r2"));
        assertEquals("선택 1번", CardLabels.number("r1"));
    }

    @Test
    void 모르는_형식은_그대로_둔다() {
        assertEquals("n3", CardLabels.number("n3"));
        assertEquals("REFRESH", CardLabels.number("REFRESH"));
        assertEquals("c", CardLabels.number("c"));
        assertEquals("", CardLabels.number(null));
    }
}
