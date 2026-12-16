package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class BattlePlayerTest {

    private final BattlePlayer player = player("태식", Character.USAGI);

    private static BattlePlayer player(String nickname, Character character) {
        return new BattlePlayer(nickname, character, new CardPile(List.of(), new Random(1)));
    }

    @Test
    void startsWithCharacterMaxHpAndNothingElse() {
        assertEquals(new BattlePlayerEntry("태식", Character.USAGI, 30, 30, 0, 0, 0, 0, 0, 0, "ALIVE"),
                player.toEntry());
    }

    @Test
    void maxHpFollowsCharacter() {
        assertEquals(40, player("a", Character.CHIIKAWA).maxHp());
        assertEquals(35, player("a", Character.HACHIWARE).maxHp());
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
    void startTurnGivesEnergyKeepsShieldAndDrawsFive() {
        BattlePlayer usagi = withStartingDeck(Character.USAGI);
        usagi.setShield(9);

        usagi.startTurn();

        assertEquals(3, usagi.energy());
        assertEquals(9, usagi.shield(), "보호막은 Battle이 라운드 사이에 비운다");
        assertEquals(5, usagi.toEntry().handSize());
        assertEquals(5, usagi.toEntry().deckSize());
    }

    @Test
    void endTurnDiscardsHandAndEnergy() {
        BattlePlayer usagi = withStartingDeck(Character.USAGI);
        usagi.startTurn();

        usagi.endTurn();

        assertEquals(0, usagi.energy());
        assertEquals(0, usagi.toEntry().handSize());
        assertEquals(5, usagi.toEntry().discardSize());
    }

    @Test
    void buffDisappearsWhenItsTurnsRunOut() {
        BattlePlayer usagi = withStartingDeck(Character.USAGI);
        usagi.setBuff(3);
        usagi.setBuffTurnsLeft(2);

        usagi.endTurn();
        assertEquals(3, usagi.buff());
        assertEquals(1, usagi.buffTurnsLeft());

        usagi.endTurn();
        assertEquals(0, usagi.buff());
        assertEquals(0, usagi.buffTurnsLeft());
    }

    private static BattlePlayer withStartingDeck(Character character) {
        List<Card> cards = StartingDecks.of(character).stream().map(kind -> new Card("c", kind)).toList();
        return new BattlePlayer("태식", character, new CardPile(cards, new Random(1)));
    }

    @Test
    void leftPlayerStaysLeft() {
        player.markLeft();

        player.markDown();

        assertEquals(BattlePlayer.State.LEFT, player.state());
        assertEquals("LEFT", player.toEntry().state());
    }
}
