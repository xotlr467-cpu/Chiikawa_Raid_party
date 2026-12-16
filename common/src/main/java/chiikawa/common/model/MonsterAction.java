package chiikawa.common.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 몬스터 행동의 정의. 효과는 한 명 피해, 모두 피해, 보호막, 다음 공격 강화의 수치로 적고 0이면 없는 것이다.
 * 예고 설명 글자는 수치로 만든다. 행동 처리(대상 고르기, 강화 더하기)는 서버가 맡는다.
 */
public enum MonsterAction {
    ROLL("도토리 구르기", 5, 0, 3, 0),
    SPORE_CLOUD("포자 구름", 0, 3, 0, 0),
    CLUB("몽둥이질", 6, 0, 0, 0),
    CACKLE("낄낄대기", 0, 0, 0, 3),
    POUNCE("덮치기", 7, 0, 0, 0),
    HARDEN("몸 굳히기", 0, 0, 8, 0),
    PUNCH("주먹질", 8, 0, 0, 0),
    SWING("휘두르기", 0, 5, 0, 0),
    CHARGE("힘 모으기", 0, 0, 10, 3),
    ROAR("포효", 0, 0, 15, 4),
    SMASH("내려치기", 14, 0, 0, 0),
    QUAKE("땅울림", 0, 8, 0, 0);

    private final String displayName;
    private final int damageOne;
    private final int damageAll;
    private final int shield;
    private final int buff;
    private final String description;

    MonsterAction(String displayName, int damageOne, int damageAll, int shield, int buff) {
        this.displayName = displayName;
        this.damageOne = damageOne;
        this.damageAll = damageAll;
        this.shield = shield;
        this.buff = buff;
        List<String> parts = new ArrayList<>();
        if (damageOne > 0) parts.add("한 명에게 피해 " + damageOne);
        if (damageAll > 0) parts.add("모두에게 피해 " + damageAll);
        if (shield > 0) parts.add("보호막 " + shield);
        if (buff > 0) parts.add("다음 공격 +" + buff);
        this.description = String.join(", ", parts);
    }

    public String displayName() { return displayName; }
    /** 살아 있는 한 명에게 주는 피해. */
    public int damageOne() { return damageOne; }
    /** 살아 있는 모두에게 주는 피해. */
    public int damageAll() { return damageAll; }
    public int shield() { return shield; }
    /** 다음 공격에 더해지는 피해. */
    public int buff() { return buff; }
    public String description() { return description; }

    /** 강화를 빼고 한 번의 공격으로 한 사람이 받는 가장 큰 피해. */
    public int hit() {
        return Math.max(damageOne, damageAll);
    }
}
