package chiikawa.common.model;

/** 지도 칸의 종류. 메시지에는 enum 이름으로 쓴다. */
public enum NodeKind {
    BATTLE("일반 전투", true),
    REST("휴식", false),
    CHEST("보물상자", false),
    UPGRADE("강화", false),
    EVENT("숲속 상인", false),
    DECK_CAMP("숲속 쉼터", false),
    AMBUSH("갈림길 매복", false),
    /** 014: 개인 골드로 카드 한 장을 사거나 그냥 지나가는 칸. */
    SHOP("상점", false),
    SPRING("맑은 샘", false),
    SHRINE("오래된 제단", false),
    ACORN_NEST("도토리 둥지", false),
    SPORE_CAVE("보라 버섯 동굴", false),
    CHIMERA_LAIR("키메라 굴", false),
    TRAINING("숲속 수련장", false),
    LIBRARY("숲속 서고", false),
    MYSTERY_BOX("수상한 상자", false),
    ELDER("숲의 장로", false),
    MID_BOSS("중간보스", true),
    FINAL_BOSS("최종보스", true);

    private final String displayName;
    private final boolean battle;

    NodeKind(String displayName, boolean battle) {
        this.displayName = displayName;
        this.battle = battle;
    }

    public String displayName() {
        return displayName;
    }

    /** 도착하면 팀 투표를 여는 이벤트 칸인지 (기존 3종 + 016 추가 9종). */
    public boolean isTeamEvent() {
        return switch (this) {
            case EVENT, DECK_CAMP, AMBUSH, SPRING, SHRINE, ACORN_NEST, SPORE_CAVE, CHIMERA_LAIR, TRAINING, LIBRARY,
                    MYSTERY_BOX, ELDER -> true;
            default -> false;
        };
    }

    /** 몬스터와 싸우는 칸인지. */
    public boolean isBattle() {
        return battle;
    }
}
