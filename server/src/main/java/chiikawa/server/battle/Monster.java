package chiikawa.server.battle;

import chiikawa.common.model.Difficulty;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import java.util.List;

/** 몬스터의 상태. 종류의 정의(MonsterKind)를 따르고, 행동 처리는 Battle이 한다. */
final class Monster extends Combatant {
    private static final List<MonsterAction> ANOKO_PHASE_TWO = List.of(
            MonsterAction.ROAR, MonsterAction.QUAKE, MonsterAction.SMASH, MonsterAction.QUAKE);

    private final MonsterKind kind;
    private int patternIndex;
    private boolean secondPhase;

    private Monster(MonsterKind kind, int maxHp) {
        super(maxHp);
        this.kind = kind;
    }

    /** @param playerCount 전투를 시작한 인원 (1~3) */
    static Monster of(MonsterKind kind, int playerCount) {
        return of(kind, playerCount, Difficulty.DEFAULT);
    }

    /** 019: 난이도 배율을 최대 HP에 건다. 보통이면 기존 수치 그대로이다. */
    static Monster of(MonsterKind kind, int playerCount, Difficulty difficulty) {
        int base = kind.maxHp(playerCount);
        return new Monster(kind, difficulty == null ? base : difficulty.scaleHp(base));
    }

    /** 002 전투의 몬스터(데카츠요). 시험에서 쓴다. */
    static Monster forPlayers(int playerCount) {
        return of(MonsterKind.DEKATSUYO, playerCount);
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
        return pattern().get(patternIndex);
    }

    /** 행동을 마치면 다음 행동으로 넘어간다. */
    void advancePattern() {
        patternIndex = (patternIndex + 1) % pattern().size();
    }

    void updatePhase() {
        if (kind == MonsterKind.ANOKO && !secondPhase && hp() > 0 && hp() <= maxHp() / 2) {
            secondPhase = true;
            patternIndex = 0;
        }
    }

    int phase() { return secondPhase ? 2 : 1; }

    private List<MonsterAction> pattern() { return secondPhase ? ANOKO_PHASE_TWO : kind.pattern(); }

    MonsterEntry toEntry() {
        return new MonsterEntry(kind.displayName(), hp(), maxHp(), shield(), buff(), intent());
    }
}
