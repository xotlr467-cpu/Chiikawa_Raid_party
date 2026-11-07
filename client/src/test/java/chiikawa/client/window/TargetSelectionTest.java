package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.client.window.WindowBattleFixtures.*;

class TargetSelectionTest {
    private static final HandCard GUARD=new HandCard("c1",CardKind.GUARD);

    @Test void includesSelfAndOnlyAlivePlayersInServerOrderAndRefreshesAfterLeave() {
        var players=List.of(player("ts",30,0,0,"ALIVE"),player("jy",40,0,3,"ALIVE"),player("guest",0,0,0,"DOWN"));
        var battle=view("jy","jy","ONGOING",players,List.of(GUARD));
        var original=TargetSelection.start("c1",battle).orElseThrow();
        assertEquals("c1",original.cardId()); assertEquals(List.of("ts","jy"),original.candidates());
        assertThrows(UnsupportedOperationException.class,()->original.candidates().clear());
        battle.accept(Message.battleState(1,"jy",50000,"ONGOING",MONSTER,
                List.of(player("ts",0,0,0,"LEFT"),player("jy",40,0,3,"ALIVE"))));
        var updated=original.refresh(battle).orElseThrow();
        assertEquals(List.of("jy"),updated.candidates());
        assertEquals(List.of("ts","jy"),original.candidates());
    }

    @Test void closesWhenTurnEndsHandChangesResultEndsOwnStateChangesOrScreenChanges() {
        var players=List.of(player("jy",40,0,3,"ALIVE"));
        var battle=view("jy","jy","ONGOING",players,List.of(GUARD));
        var selection=TargetSelection.start("c1",battle).orElseThrow();
        assertTrue(selection.refresh(view("jy","ts","ONGOING",players,List.of(GUARD))).isEmpty());
        assertTrue(selection.refresh(view("jy","jy","ONGOING",players,List.of())).isEmpty());
        assertTrue(selection.refresh(view("jy","jy","DEFEAT",players,List.of(GUARD))).isEmpty());
        assertTrue(selection.refresh(view("jy","jy","ONGOING",List.of(player("jy",0,0,0,"DOWN")),List.of(GUARD))).isEmpty());
        for(ScreenState screen:List.of(ScreenState.CONNECT,ScreenState.LOBBY,ScreenState.RESULT)) {
            assertTrue(selection.refresh(battle,screen).isEmpty());
        }
    }

    @Test void noCandidatesOrMissingOrNonAllyCardCannotOpenButLowEnergyCan() {
        var alive=List.of(player("jy",40,0,0,"ALIVE"));
        var battle=view("jy","jy","ONGOING",alive,List.of(GUARD));
        assertTrue(TargetSelection.start("c1",battle).isPresent());
        assertTrue(TargetSelection.start("missing",battle).isEmpty());
        assertTrue(TargetSelection.start("c2",view("jy","jy","ONGOING",alive,
                List.of(new HandCard("c2",CardKind.COMBO)))).isEmpty());
        var down=view("jy","jy","ONGOING",List.of(player("jy",0,0,0,"DOWN")),List.of(GUARD));
        assertEquals(List.of(),TargetSelection.candidates(down));
        assertTrue(TargetSelection.start("c1",down).isEmpty());
    }
}
