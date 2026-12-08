package chiikawa.common.model;

/** 한 판의 단계. 메시지 RUN_STATE의 phase에 enum 이름으로 쓴다. */
public enum RunPhase {
    VOTE,
    EVENT,
    BATTLE,
    REWARD,
    UPGRADE,
    REMOVE,
    VICTORY,
    DEFEAT;

    public boolean isVoting() {
        return this == VOTE || this == EVENT;
    }

    public boolean isChoosing() {
        return this == REWARD || this == UPGRADE || this == REMOVE;
    }

    /** 판이 끝났는지. */
    public boolean isOver() {
        return this == VICTORY || this == DEFEAT;
    }
}
