package chiikawa.common.model;

/** 예고 표시용 정의. 행동 처리는 서버에 둔다. */
public enum MonsterAction {
    CLAW("할퀴기","한 명에게 피해 8"),
    SWEEP("휩쓸기","모두에게 피해 5"),
    HUNKER("웅크리기","보호막 10, 다음 공격 +3");

    private final String displayName;
    private final String description;
    MonsterAction(String displayName,String description) {
        this.displayName=displayName; this.description=description;
    }
    public String displayName() { return displayName; }
    public String description() { return description; }
}
