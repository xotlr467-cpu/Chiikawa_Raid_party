package chiikawa.client.window;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 결과 화면 반응형 폭 계산: 1100×590 같은 좁은 창에서도 표 7열과 3인 전투 상태가 겹치지 않아야 한다. */
class ResultPaneLayoutTest {
    /** 7글자 한글 닉네임(17px 기준) + 초상화 40 + 간격 12. */
    private static final double SEVEN_CHAR_NAME = 7 * 17 + 40 + 12;
    /** 3인 전투 줄 최소폭: 여백·초상화·이름 7글자·기력 막대·HP 숫자·상태 꼬리표·간격 + 페이지 여백. */
    private static final double BATTLE_ROW = 4 + 28 + 112 + 40 + 48 + 54 + 5 * 6 + 22;

    @Test
    void splitAlwaysFillsJournalWithoutOverlap() {
        for (double window : new double[] {1000, 1100, 1180, 1280, 1600}) {
            double inner = ResultPane.journalInner(window);
            double[] split = ResultPane.journalSplit(inner);
            assertEquals(inner, split[0] + split[1], 0.001, "window " + window);
            assertTrue(split[1] >= ResultPane.RIGHT_MIN || split[0] == 0, "window " + window);
            assertTrue(split[0] <= ResultPane.LEFT_MAX, "window " + window);
        }
    }

    @Test
    void allSevenColumnsFitInsideLeftPageAt1100() {
        double left = ResultPane.journalSplit(ResultPane.journalInner(1100))[0];
        double[] columns = ResultPane.tableColumns(left);
        double table = columns[0] + 6 * columns[1] + ResultPane.TABLE_CHROME;
        assertTrue(table <= left + 0.001, "table " + table + " > page " + left);
        assertTrue(columns[0] >= SEVEN_CHAR_NAME, "name column " + columns[0]);
        assertTrue(columns[1] >= 64, "number column " + columns[1]);
    }

    @Test
    void rightPageKeepsThreeBattleRowsAt1100() {
        double right = ResultPane.journalSplit(ResultPane.journalInner(1100))[1];
        assertTrue(right >= BATTLE_ROW, "right page " + right);
    }

    @Test
    void wideWindowKeepsOriginalProportions() {
        double left = ResultPane.journalSplit(ResultPane.journalInner(1280))[0];
        double[] columns = ResultPane.tableColumns(left);
        assertTrue(left > 740, "left " + left);
        assertTrue(columns[1] > ResultPane.NARROW_NUMBER, "number " + columns[1]);
        assertTrue(columns[0] <= ResultPane.NAME_MAX && columns[1] <= ResultPane.NUMBER_MAX);
    }

    @Test
    void degenerateWidthsStayNonNegative() {
        double[] split = ResultPane.journalSplit(-10);
        assertEquals(0, split[0]); assertEquals(0, split[1]);
        double[] columns = ResultPane.tableColumns(10);
        assertTrue(columns[0] >= 0 && columns[1] >= 0);
    }
}
