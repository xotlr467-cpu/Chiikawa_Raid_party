package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import org.junit.jupiter.api.Test;

class MonsterTest {

    @Test
    void hpDependsOnPlayerCount() {
        assertEquals(45, Monster.forPlayers(1).maxHp());
        assertEquals(80, Monster.forPlayers(2).maxHp());
        assertEquals(110, Monster.forPlayers(3).maxHp());
    }

    @Test
    void rejectsPlayerCountWithoutValues() {
        assertThrows(IllegalArgumentException.class, () -> Monster.forPlayers(0));
        assertThrows(IllegalArgumentException.class, () -> Monster.forPlayers(4));
    }

    @Test
    void startsFullWithClawAsFirstIntent() {
        assertEquals(new MonsterEntry("큰괴물", 80, 80, 0, 0, MonsterAction.CLAW),
                Monster.forPlayers(2).toEntry());
    }

    @Test
    void hpStaysBetweenZeroAndMax() {
        Monster monster = Monster.forPlayers(1);

        monster.setHp(-1);
        assertEquals(0, monster.hp());

        monster.setHp(46);
        assertEquals(45, monster.hp());
    }

    @Test
    void shieldAndBuffDoNotGoBelowZero() {
        Monster monster = Monster.forPlayers(1);

        monster.setShield(-1);
        monster.setBuff(-1);

        assertEquals(0, monster.shield());
        assertEquals(0, monster.buff());
    }

    @Test
    void entryShowsChangedValues() {
        Monster monster = Monster.forPlayers(1);
        monster.setHp(20);
        monster.setShield(10);
        monster.setBuff(3);

        assertEquals(new MonsterEntry("큰괴물", 20, 45, 10, 3, MonsterAction.CLAW), monster.toEntry());
    }
}
