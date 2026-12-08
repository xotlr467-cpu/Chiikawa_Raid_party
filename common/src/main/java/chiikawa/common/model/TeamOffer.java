package chiikawa.common.model;

/** 서버가 판에 제시하는 팀 투표 선택지. */
public enum TeamOffer {
    HERBS("약초 받기", "살아 있는 팀원 모두 최대 HP의 15% 회복", 15),
    UPGRADE("카드 강화하기", "팀원 모두 최대 HP의 10%를 지불하고 각자 카드 한 장 강화", 10),
    REMOVE("덱 정리하기", "팀원 모두 최대 HP의 5%를 지불하고 각자 카드 한 장 제거", 5),
    CAMP_SKIP("그대로 떠나기", "HP와 덱을 그대로 유지하고 다음 칸으로 이동", 0),
    AMBUSH_SKIP("우회하기", "전투를 피하고 다음 칸으로 이동", 0),
    AMBUSH_FIGHT("맞서 싸우기", "고블린과 싸우고 승리하면 일반 전투 보상 획득", 0),
    RELIC_SHIELD("나무 방패", "이후 각 전투의 첫 라운드에 생존 팀원 모두 보호막 3", 0),
    RELIC_REST("따뜻한 모닥불", "이후 휴식 칸 회복량이 최대 HP의 30%에서 40%로 증가", 0);

    private final String title;
    private final String description;
    private final int percent;

    TeamOffer(String title, String description, int percent) {
        this.title = title;
        this.description = description;
        this.percent = percent;
    }

    public String title() { return title; }
    public String description() { return description; }
    public int hpAmount(int maxHp) { return percent == 0 ? 0 : Math.max(1, maxHp * percent / 100); }

    public boolean isRelic() { return this == RELIC_SHIELD || this == RELIC_REST; }

    public static boolean isKey(String text) {
        for (TeamOffer offer : values()) {
            if (offer.name().equals(text)) return true;
        }
        return false;
    }
}
