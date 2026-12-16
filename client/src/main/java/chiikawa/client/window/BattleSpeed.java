package chiikawa.client.window;

/**
 * 전투 연출 속도. 화면의 움직임(GIF·다가가기·효과 숫자·HP 막대)만 빠르게 하며, 서버의 차례 시간과
 * 남은 시간 표시는 바꾸지 않는다. 같은 배율을 GIF와 이동에 함께 걸어 공격이 닿는 순간이 어긋나지 않는다.
 */
enum BattleSpeed {
    NORMAL(1.0, "1배"),
    FAST(1.5, "1.5배"),
    FASTER(2.0, "2배");

    private final double rate;
    private final String label;

    BattleSpeed(double rate, String label) {
        this.rate = rate;
        this.label = label;
    }

    /** JavaFX Animation.setRate에 넘길 배율. */
    double rate() { return rate; }
    String label() { return label; }
    String accessibleText() { return "전투 애니메이션 속도 " + label; }

    /** 배율이 걸린 실제 시간(ms). */
    double scaled(double millis) { return millis / rate; }

    BattleSpeed next() { return values()[(ordinal() + 1) % values().length]; }
}
