package chiikawa.common.model;

/** 한 판의 단계. 메시지 RUN_STATE의 phase에 enum 이름으로 쓴다. */
public enum RunPhase {
    VOTE,
    EVENT,
    BATTLE,
    REWARD,
    UPGRADE,
    REMOVE,
    /** 014: 상점. 사람마다 카드 한 장을 사거나 무료로 지나간다. */
    SHOP,
    VICTORY,
    DEFEAT;

    public boolean isVoting() {
        return this == VOTE || this == EVENT;
    }

    public boolean isChoosing() {
        return this == REWARD || this == UPGRADE || this == REMOVE || this == SHOP;
    }

    /** 판이 끝났는지. */
    public boolean isOver() {
        return this == VICTORY || this == DEFEAT;
    }
}
