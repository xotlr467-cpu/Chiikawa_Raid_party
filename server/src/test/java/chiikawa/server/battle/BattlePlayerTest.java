package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import org.junit.jupiter.api.Test;

class BattlePlayerTest {

    private final BattlePlayer player = new BattlePlayer("태식", Character.USAGI);

    @Test
    void startsWithCharacterMaxHpAndNothingElse() {
        assertEquals(new BattlePlayerEntry("태식", Character.USAGI, 30, 30, 0, 0, 0, 0, 0, 0, "ALIVE"),
                player.toEntry());
    }

    @Test
    void maxHpFollowsCharacter() {
        assertEquals(40, new BattlePlayer("a", Character.CHIIKAWA).maxHp());
        assertEquals(35, new BattlePlayer("a", Character.HACHIWARE).maxHp());
    }

    @Test
    void hpStaysBetweenZeroAndMax() {
        player.setHp(-5);
        assertEquals(0, player.hp());

        player.setHp(31);
        assertEquals(30, player.hp());
    }

    @Test
    void shieldBuffAndEnergyDoNotGoBelowZero() {
        player.setShield(-1);
        player.setBuff(-1);
        player.setBuffTurnsLeft(-1);
        player.setEnergy(-1);

        assertEquals(0, player.shield());
        assertEquals(0, player.buff());
        assertEquals(0, player.buffTurnsLeft());
        assertEquals(0, player.energy());
    }

    @Test
    void entryShowsChangedValues() {
        player.setHp(12);
        player.setShield(6);
        player.setBuff(3);
        player.setEnergy(2);

        assertEquals(new BattlePlayerEntry("태식", Character.USAGI, 12, 30, 6, 3, 2, 0, 0, 0, "ALIVE"),
                player.toEntry());
    }

    @Test
    void downPlayerCanOnlyBecomeLeft() {
        player.markDown();
        assertEquals(BattlePlayer.State.DOWN, player.state());

        player.markDown();
        assertEquals(BattlePlayer.State.DOWN, player.state());

        player.markLeft();
        assertEquals(BattlePlayer.State.LEFT, player.state());
    }

    @Test
    void leftPlayerStaysLeft() {
        player.markLeft();

        player.markDown();

        assertEquals(BattlePlayer.State.LEFT, player.state());
        assertEquals("LEFT", player.toEntry().state());
    }
}
