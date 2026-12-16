package chiikawa.common.model;

/** 두 층마다 바뀌는 원정 지역. 출발 전에는 첫 지역을 보여 준다. */
public enum RunRegion {
    FOREST("숲", "battle-floor-2"), BEACH("해변", "beach"),
    SNOW("설산", "snow"), CAVE("동굴", "battle-floor-5"), CASTLE("성", "castle");

    private final String title;
    private final String image;

    RunRegion(String title, String image) {
        this.title = title;
        this.image = image;
    }

    public String title() { return title; }
    public String background() { return "backgrounds/" + image + ".png"; }

    public static RunRegion at(int floor) {
        if (floor < 0 || floor > 10) throw new IllegalArgumentException("범위 밖의 층 " + floor);
        return values()[Math.max(0, floor - 1) / 2];
    }
}
