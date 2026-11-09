package chiikawa.server.battle;

import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;

/** 몬스터의 상태. 종류의 정의(MonsterKind)를 따르고, 행동 처리는 Battle이 한다. */
final class Monster extends Combatant {

    private final MonsterKind kind;
    private int patternIndex;

    private Monster(MonsterKind kind, int maxHp) {
        super(maxHp);
        this.kind = kind;
    }

    /** @param playerCount 전투를 시작한 인원 (1~3) */
    static Monster of(MonsterKind kind, int playerCount) {
        return new Monster(kind, kind.maxHp(playerCount));
    }

    /** 002 전투의 몬스터(초록 큰 녀석). 시험에서 쓴다. */
    static Monster forPlayers(int playerCount) {
        return of(MonsterKind.GREEN_BIG, playerCount);
    }

    MonsterKind kind() {
        return kind;
    }

    @Override
    String logName() {
        return BattleEntries.MONSTER_TARGET;
    }

    /** 다음 행동. 모두에게 예고한다. */
    MonsterAction intent() {
        return kind.pattern().get(patternIndex);
    }

    /** 행동을 마치면 다음 행동으로 넘어간다. */
    void advancePattern() {
        patternIndex = (patternIndex + 1) % kind.pattern().size();
    }

    MonsterEntry toEntry() {
        return new MonsterEntry(kind.displayName(), hp(), maxHp(), shield(), buff(), intent());
    }
}
