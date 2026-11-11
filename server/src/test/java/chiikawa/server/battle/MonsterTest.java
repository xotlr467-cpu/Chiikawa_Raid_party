package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import org.junit.jupiter.api.Test;

class MonsterTest {

    @Test
    void hpDependsOnPlayerCount() {
        assertEquals(40, Monster.forPlayers(1).maxHp());
        assertEquals(85, Monster.forPlayers(2).maxHp());
        assertEquals(200, Monster.forPlayers(3).maxHp());
    }

    @Test
    void rejectsPlayerCountWithoutValues() {
        assertThrows(IllegalArgumentException.class, () -> Monster.forPlayers(0));
        assertThrows(IllegalArgumentException.class, () -> Monster.forPlayers(4));
    }

    @Test
    void startsFullWithClawAsFirstIntent() {
        assertEquals(new MonsterEntry("데카츠요", 85, 85, 0, 0, MonsterAction.PUNCH),
                Monster.forPlayers(2).toEntry());
    }

    @Test
    void hpStaysBetweenZeroAndMax() {
        Monster monster = Monster.forPlayers(1);

        monster.setHp(-1);
        assertEquals(0, monster.hp());

        monster.setHp(41);
        assertEquals(40, monster.hp());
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

        assertEquals(new MonsterEntry("데카츠요", 20, 40, 10, 3, MonsterAction.PUNCH), monster.toEntry());
    }
}
