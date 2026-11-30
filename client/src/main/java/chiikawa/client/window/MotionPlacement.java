package chiikawa.client.window;

/**
 * GIF 한 개를 그림 칸(size × size) 안 어디에 얼마 크기로 그릴지 정한다. 화면 없이 시험한다.
 * <p>
 * GIF마다 투명 여백을 잘라 내고(ImageCatalog) 그대로 칸에 꽉 채우면, 움직임이 큰 공격·맞음 GIF는 잘린 범위가 넓어
 * 몬스터가 작아지고 발 위치도 바뀐다. 그래서 기준(대기) GIF와 같은 판 크기로 그려진 GIF는 기준과 같은 배율,
 * 같은 원점으로 그린다. 그러면 대기 모습은 지금과 같고, 공격·맞음은 크기가 그대로인 채 칸 밖으로 조금 나갈 수 있다.
 */
record MotionPlacement(double x, double y, double width, double height) {

    /** GIF 원래 판 크기와, 그 안에서 잘라 낸 불투명 범위(px). */
    record Box(int canvasWidth, int canvasHeight, int x, int y, int width, int height) {
        boolean sameCanvas(Box other) {
            return other != null && canvasWidth == other.canvasWidth && canvasHeight == other.canvasHeight;
        }
    }

    /** 잘라 낸 그림을 칸 가운데에 비율을 지켜 꽉 차게 둔다. 기준이 없을 때의 기존 방식이다. */
    static MotionPlacement fit(double size, Box clip) {
        double scale = Math.min(size / clip.width(), size / clip.height());
        double width = clip.width() * scale;
        double height = clip.height() * scale;
        return new MotionPlacement((size - width) / 2, (size - height) / 2, width, height);
    }

    /**
     * 기준 GIF가 칸에 꽉 차는 배율과 위치로 clip을 둔다. 판 크기가 다르면 같은 좌표계라고 볼 수 없어 {@link #fit}으로 둔다.
     *
     * @param reference 기준(대기) GIF의 범위. 없으면 null
     */
    static MotionPlacement of(double size, Box reference, Box clip) {
        if (!clip.sameCanvas(reference)) {
            return fit(size, clip);
        }
        MotionPlacement base = fit(size, reference);
        double scale = base.width() / reference.width();
        return new MotionPlacement(
                base.x() + (clip.x() - reference.x()) * scale,
                base.y() + (clip.y() - reference.y()) * scale,
                clip.width() * scale,
                clip.height() * scale);
    }
}
