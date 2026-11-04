package chiikawa.server.battle;

import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import java.util.List;

/** 몬스터의 상태와 기준값. 규칙은 Battle이 처리하고 여기서는 값의 범위만 지킨다. */
final class Monster {

    /** 메시지에 그대로 쓰므로 공백·콜론·쉼표를 넣지 않는다. */
    private static final String NAME = "큰괴물";
    private static final List<Integer> MAX_HP_BY_PLAYER_COUNT = List.of(45, 80, 110);
    private static final List<MonsterAction> PATTERN =
            List.of(MonsterAction.CLAW, MonsterAction.SWEEP, MonsterAction.HUNKER);

    private final int maxHp;
    private int hp;
    private int shield;
    private int buff;
    private int patternIndex;

    private Monster(int maxHp) {
        this.maxHp = maxHp;
        this.hp = maxHp;
    }

    /** @param playerCount 전투를 시작한 인원 (1~3) */
    static Monster forPlayers(int playerCount) {
        if (playerCount < 1 || playerCount > MAX_HP_BY_PLAYER_COUNT.size()) {
            throw new IllegalArgumentException("인원이 올바르지 않습니다: " + playerCount);
        }
        return new Monster(MAX_HP_BY_PLAYER_COUNT.get(playerCount - 1));
    }

    int maxHp() {
        return maxHp;
    }

    int hp() {
        return hp;
    }

    void setHp(int hp) {
        this.hp = Math.clamp(hp, 0, maxHp);
    }

    int shield() {
        return shield;
    }

    void setShield(int shield) {
        this.shield = Math.max(0, shield);
    }

    int buff() {
        return buff;
    }

    void setBuff(int buff) {
        this.buff = Math.max(0, buff);
    }

    /** 다음 행동. 모두에게 예고한다. */
    MonsterAction intent() {
        return PATTERN.get(patternIndex);
    }

    MonsterEntry toEntry() {
        return new MonsterEntry(NAME, hp, maxHp, shield, buff, intent());
    }
}
