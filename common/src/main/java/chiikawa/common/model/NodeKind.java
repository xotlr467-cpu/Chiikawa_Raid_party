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

    /** 몬스터와 싸우는 칸인지. */
    public boolean isBattle() {
        return battle;
    }
}
