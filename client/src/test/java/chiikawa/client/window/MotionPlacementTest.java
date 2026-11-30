package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chiikawa.client.window.MotionPlacement.Box;
import org.junit.jupiter.api.Test;

class MotionPlacementTest {
    private static final double EPSILON = 1e-9;
    private static final double SIZE = 190;
    // 실제 고블린 GIF(512×512)의 불투명 범위: 대기 (120,134)~(392,405), 공격 (117,139)~(441,405), 맞음 (93,92)~(389,405)
    private static final Box IDLE = new Box(512, 512, 120, 134, 272, 271);
    private static final Box ATTACK = new Box(512, 512, 117, 139, 324, 266);
    private static final Box HIT = new Box(512, 512, 93, 92, 296, 313);

    @Test void idleStaysWhereItWasBeforeTheFix() {
        MotionPlacement fit = MotionPlacement.fit(SIZE, IDLE);
        MotionPlacement placed = MotionPlacement.of(SIZE, IDLE, IDLE);
        assertEquals(fit, placed);
        assertEquals(SIZE, Math.max(placed.width(), placed.height()), EPSILON);
    }

    @Test void attackAndHitKeepTheIdleScale() {
        double idleScale = MotionPlacement.of(SIZE, IDLE, IDLE).width() / IDLE.width();
        for (Box clip : new Box[] {ATTACK, HIT}) {
            MotionPlacement placed = MotionPlacement.of(SIZE, IDLE, clip);
            assertEquals(idleScale, placed.width() / clip.width(), EPSILON);
            assertEquals(idleScale, placed.height() / clip.height(), EPSILON);
        }
        // 기존 방식은 공격 GIF를 칸에 다시 꽉 채워 대기보다 작게(약 84%) 그렸다.
        double oldScale = MotionPlacement.fit(SIZE, ATTACK).width() / ATTACK.width();
        assertEquals(0.84, oldScale / idleScale, 0.01);
    }

    @Test void feetStayOnTheSameLine() {
        MotionPlacement idle = MotionPlacement.of(SIZE, IDLE, IDLE);
        for (Box clip : new Box[] {ATTACK, HIT}) {
            MotionPlacement placed = MotionPlacement.of(SIZE, IDLE, clip);
            assertEquals(idle.y() + idle.height(), placed.y() + placed.height(), EPSILON);
        }
    }

    @Test void sameCanvasPixelsLandOnTheSameScreenPoint() {
        MotionPlacement idle = MotionPlacement.of(SIZE, IDLE, IDLE);
        MotionPlacement attack = MotionPlacement.of(SIZE, IDLE, ATTACK);
        double scale = idle.width() / IDLE.width();
        // 원래 판의 (200, 300) 점은 어느 GIF에서든 화면의 같은 곳에 그려진다.
        assertEquals(idle.x() + (200 - IDLE.x()) * scale, attack.x() + (200 - ATTACK.x()) * scale, EPSILON);
        assertEquals(idle.y() + (300 - IDLE.y()) * scale, attack.y() + (300 - ATTACK.y()) * scale, EPSILON);
    }

    @Test void differentCanvasOrNoReferenceFallsBackToFit() {
        Box otherCanvas = new Box(443, 443, 13, 41, 383, 360);
        assertEquals(MotionPlacement.fit(SIZE, otherCanvas), MotionPlacement.of(SIZE, IDLE, otherCanvas));
        assertEquals(MotionPlacement.fit(SIZE, ATTACK), MotionPlacement.of(SIZE, null, ATTACK));
    }

    @Test void fitCentersInsideTheBox() {
        MotionPlacement fit = MotionPlacement.fit(SIZE, new Box(512, 512, 0, 0, 200, 100));
        assertEquals(190, fit.width(), EPSILON);
        assertEquals(95, fit.height(), EPSILON);
        assertEquals(0, fit.x(), EPSILON);
        assertEquals(47.5, fit.y(), EPSILON);
    }
}
