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
    RELIC_REST("따뜻한 모닥불", "이후 휴식 칸 회복량이 최대 HP의 30%에서 40%로 증가", 0),
    RELIC_HERB_POUCH("약초 주머니", "이후 전투에서 이기면 살아 있는 팀원 모두 최대 HP의 10% 회복", 0),
    RELIC_BELL("부활 방울", "이후 전투 승리 뒤 쓰러진 팀원이 최대 HP의 20% 대신 50%로 일어남", 0),
    RELIC_HERB_MAP("약초 지도", "이후 숲속 상인의 약초 회복량이 최대 HP의 15%에서 30%로 증가", 0),
    RELIC_WHETSTONE("튼튼한 숫돌", "이후 카드 강화하기·덱 정리하기에서 HP를 지불하지 않음", 0),
    RELIC_DETOUR("지름길 지도", "이후 매복을 우회하면 살아 있는 팀원 모두 최대 HP의 15% 회복", 0),
    RELIC_TENT("휴대 텐트", "이후 숲속 쉼터에서 그대로 떠나면 살아 있는 팀원 모두 최대 HP의 15% 회복", 0),
    RELIC_BANNER("토벌 깃발", "이후 보스 전투의 첫 라운드에 생존 팀원 모두 보호막 8", 0),
    RELIC_ACORN("단단한 도토리", "팀원 모두 최대 HP +10, 얻는 즉시 HP 10 회복", 0);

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
    public String descriptionWith(TeamOffer relic) {
        if (relic == RELIC_WHETSTONE && (this == REMOVE || this == UPGRADE))
            return this == REMOVE ? "HP 지불 없이 각자 한 장 제거" : "HP 지불 없이 각자 한 장 강화";
        if (relic == RELIC_HERB_MAP && this == HERBS) return "살아 있는 팀원 모두 최대 HP의 30% 회복";
        if ((relic == RELIC_TENT && this == CAMP_SKIP) || (relic == RELIC_DETOUR && this == AMBUSH_SKIP))
            return "지나가며 살아 있는 팀원 모두 최대 HP의 15% 회복";
        return description;
    }

    public int hpAmount(int maxHp) { return percent == 0 ? 0 : Math.max(1, maxHp * percent / 100); }

    public boolean isRelic() { return name().startsWith("RELIC_"); }

    /** 중간보스 전리품 후보 전체 (선언 순서). */
    public static java.util.List<TeamOffer> relics() {
        return java.util.Arrays.stream(values()).filter(TeamOffer::isRelic).toList();
    }

    public static boolean isKey(String text) {
        for (TeamOffer offer : values()) {
            if (offer.name().equals(text)) return true;
        }
        return false;
    }
}
