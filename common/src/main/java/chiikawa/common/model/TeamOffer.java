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
    RELIC_ACORN("단단한 도토리", "팀원 모두 최대 HP +10, 얻는 즉시 HP 10 회복", 0),

    // 016: 새 이벤트 9종. HP 지불은 HP를 1 아래로 내리지 않는다.
    SPRING_DRINK("샘물 마시기", "살아 있는 팀원 모두 최대 HP의 25% 회복", 25),
    SPRING_BATHE("샘물에 카드 적시기", "각자 덱에서 무작위 카드 한 장 자동 강화", 0),
    SHRINE_PRAY("조용히 기도하기", "HP 비율이 가장 낮은 팀원 한 명이 최대 HP의 40% 회복", 40),
    SHRINE_OFFER("피의 공물 바치기", "팀원 모두 최대 HP의 20%를 지불하고 각자 중간보스급 보상 카드 한 장 선택", 20),
    NEST_GATHER("도토리 줍기", "살아 있는 팀원 모두 최대 HP의 12% 회복", 12),
    NEST_RAID("둥지 습격하기", "도토링과 싸우고 승리하면 일반 전투 보상 획득", 0),
    CAVE_SNEAK("숨죽여 지나가기", "포자를 마셔 팀원 모두 최대 HP의 8%를 잃고 다음 칸으로 이동", 8),
    CAVE_EXPLORE("동굴 깊이 들어가기", "보라송이와 싸우고 승리하면 일반 전투 보상 획득", 0),
    LAIR_BAIT("미끼 던지기", "각자 덱에서 무작위 카드 한 장을 미끼로 잃고 전투를 피함", 0),
    LAIR_FIGHT("키메라와 싸우기", "키메라와 싸우고 승리하면 일반 전투 보상 획득", 0),
    TRAINING_FOCUS("집중 수련", "HP 지불 없이 각자 카드 한 장을 골라 강화", 0),
    TRAINING_SPAR("실전 대련", "팀원 모두 최대 HP의 15%를 지불하고 각자 무작위 카드 두 장 자동 강화", 15),
    LIBRARY_STUDY("책 읽기", "각자 일반 전투 보상 카드 한 장 선택", 0),
    LIBRARY_COPY("비법서 베끼기", "팀원 모두 최대 HP의 10%를 지불하고 각자 내 덱 카드 세 장 중 한 장 복제", 10),
    BOX_PRY("조심히 비틀어 열기", "팀원 모두 최대 HP의 5%를 지불하고 각자 무작위 카드 한 장 획득", 5),
    BOX_OPEN("단숨에 열기", "반반 확률로 팀원 모두 최대 HP의 20% 회복 또는 10% 피해", 20),
    ELDER_TEA("장로의 차 마시기", "HP가 절반 이하인 팀원만 최대 HP의 35% 회복", 35),
    ELDER_ADVICE("장로의 조언 듣기", "HP 지불 없이 각자 카드 한 장 제거", 0),

    /** 팀 이벤트의 선택지가 모두 막혔을 때만 서버가 대신 내놓는 무료 통과. */
    EVENT_PASS("그냥 지나가기", "할 수 있는 일이 없어 HP와 덱을 그대로 두고 다음 칸으로 이동", 0);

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
