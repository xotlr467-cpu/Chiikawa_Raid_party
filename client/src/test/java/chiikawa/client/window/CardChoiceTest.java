package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.TargetKind;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.client.window.WindowBattleFixtures.*;

class CardChoiceTest {
    @Test void upgradedHandUsesUpgradedNameAndDescription() {
        var battle=view("jy","jy","ONGOING",List.of(player("jy",40,0,3,"ALIVE")),List.of());
        var card=new chiikawa.common.model.CardRef(CardKind.KONG,true);
        var choice=CardChoice.from(new HandCard("c3",card),battle);
        assertEquals(card.displayName(),choice.name());
        assertEquals(card.description(),choice.description());
        assertEquals(card.cost(),choice.cost());
    }
    @Test void allCardMetadataAndTargetRequirementsComeFromCommonDefinitions() {
        for (CardKind kind : CardKind.values()) {
            HandCard card=new HandCard("c7",kind);
            var battle=view("jy","jy","ONGOING",List.of(player("jy",40,0,3,"ALIVE")),List.of(card));
            var choice=CardChoice.from(card,battle);
            assertEquals("c7",choice.id()); assertEquals(kind,choice.kind());
            assertEquals(kind.displayName(),choice.name()); assertEquals(kind.cost(),choice.cost());
            assertEquals(kind.description(),choice.description());
            assertEquals(kind.target()==TargetKind.ALLY,choice.needsTarget());
            assertTrue(choice.usable()); assertFalse(choice.dimmed());
        }
    }

    @Test void notEnoughEnergyDimsButDoesNotBlockOwnTurnAndZeroCostStaysBright() {
        var battle=view("jy","jy","ONGOING",List.of(player("jy",40,0,0,"ALIVE")),List.of());
        var costly=CardChoice.from(new HandCard("c1",CardKind.COMBO),battle);
        assertTrue(costly.dimmed()); assertTrue(costly.usable());
        var free=CardChoice.from(new HandCard("c2",CardKind.URA),battle);
        assertFalse(free.dimmed()); assertTrue(free.usable());
        var exact=view("jy","jy","ONGOING",List.of(player("jy",40,0,1,"ALIVE")),List.of());
        assertFalse(CardChoice.from(new HandCard("c1",CardKind.COMBO),exact).dimmed());
    }

    @Test void otherTurnDownLeftEndedOrMissingPlayerCannotUseCards() {
        HandCard card=new HandCard("c1",CardKind.GUARD);
        assertFalse(CardChoice.from(card,view("jy","ts","ONGOING",List.of(player("jy",40,0,3,"ALIVE")),List.of())).usable());
        for(String state:List.of("DOWN","LEFT")) {
            var choice=CardChoice.from(card,view("jy","jy","ONGOING",List.of(player("jy",0,0,3,state)),List.of()));
            assertFalse(choice.usable()); assertFalse(choice.dimmed());
        }
        for(String result:List.of("VICTORY","DEFEAT")) {
            assertFalse(CardChoice.from(card,view("jy","jy",result,List.of(player("jy",40,0,3,"ALIVE")),List.of())).usable());
        }
        assertFalse(CardChoice.from(card,view("jy","jy","ONGOING",List.of(player("ts",40,0,3,"ALIVE")),List.of())).usable());
        assertFalse(CardChoice.from(card,new chiikawa.client.BattleView()).usable());
    }
}
