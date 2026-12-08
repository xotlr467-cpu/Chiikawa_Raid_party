package chiikawa.common.model;

/** 숲속 상인의 두 팀 투표 선택지. */
public enum ForestOffer {
    HERBS("약초 받기", "살아 있는 팀원 모두 최대 HP의 15% 회복", 15),
    UPGRADE("카드 강화하기", "팀원 모두 최대 HP의 10%를 지불하고 각자 카드 한 장 강화", 10);

    private final String title;
    private final String description;
    private final int percent;

    ForestOffer(String title, String description, int percent) {
        this.title = title;
        this.description = description;
        this.percent = percent;
    }

    public String title() { return title; }
    public String description() { return description; }
    public int hpAmount(int maxHp) { return Math.max(1, maxHp * percent / 100); }
}
