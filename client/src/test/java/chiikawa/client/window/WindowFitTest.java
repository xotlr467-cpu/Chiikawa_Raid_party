package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WindowFitTest {
    private static final double EPSILON = 1e-9;

    @Test void baseWindowKeepsOriginalSize() {
        assertEquals(1, WindowFit.scale(1280, 720), EPSILON);
        assertEquals(0, WindowFit.offsetX(1280, 720), EPSILON);
        assertEquals(0, WindowFit.offsetY(1280, 720), EPSILON);
    }

    @Test void maximizedWindowGrowsByTheShorterSide() {
        double scale = WindowFit.scale(1920, 1032);
        assertEquals(1032.0 / 720, scale, EPSILON);
        assertEquals((1920 - 1280 * scale) / 2, WindowFit.offsetX(1920, 1032), EPSILON);
        assertEquals(0, WindowFit.offsetY(1920, 1032), EPSILON);
    }

    @Test void wideAndTallWindowsKeepSixteenByNineWithMargins() {
        assertEquals(1, WindowFit.scale(2560, 720), EPSILON);
        assertEquals(640, WindowFit.offsetX(2560, 720), EPSILON);
        assertEquals(1, WindowFit.scale(1280, 1440), EPSILON);
        assertEquals(360, WindowFit.offsetY(1280, 1440), EPSILON);
    }

    @Test void smallestWindowIsThreeQuarters() {
        assertEquals(0.75, WindowFit.scale(WindowFit.MIN_WIDTH, WindowFit.MIN_HEIGHT), EPSILON);
    }

    @Test void emptyWindowDoesNotCollapseTheBoard() {
        assertEquals(1, WindowFit.scale(0, 720), EPSILON);
        assertEquals(1, WindowFit.scale(1280, -1), EPSILON);
    }
}
