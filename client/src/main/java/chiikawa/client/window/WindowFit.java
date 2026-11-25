package chiikawa.client.window;

/**
 * 창 안쪽 크기에서 1280×720 판의 배율과 가운데 여백을 정한다 (007 data-model 2번).
 * 가로와 세로에 같은 배율을 써서 16:9를 지킨다. 화면 없이 시험한다.
 */
final class WindowFit {
    static final double BASE_WIDTH = 1280;
    static final double BASE_HEIGHT = 720;
    /** 창 안쪽의 가장 작은 크기. 기준의 75%이다. */
    static final double MIN_WIDTH = 960;
    static final double MIN_HEIGHT = 540;

    private WindowFit() {
    }

    /** 판 전체에 거는 배율. 창이 아직 크기를 갖지 않았으면 1이다. */
    static double scale(double width, double height) {
        if (width <= 0 || height <= 0) {
            return 1;
        }
        return Math.min(width / BASE_WIDTH, height / BASE_HEIGHT);
    }

    /** 판을 가운데에 놓을 때 왼쪽 여백. */
    static double offsetX(double width, double height) {
        return (width - BASE_WIDTH * scale(width, height)) / 2;
    }

    /** 판을 가운데에 놓을 때 위쪽 여백. */
    static double offsetY(double width, double height) {
        return (height - BASE_HEIGHT * scale(width, height)) / 2;
    }
}
