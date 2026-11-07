package chiikawa.client.window;

import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.client.window.WindowBattleFixtures.*;

class StateChangeTest {
    @Test void firstStateAndIdenticalStatesProduceNoAnimation() {
        var current = new StateChange.Snapshot(1,"jy","ONGOING",MONSTER,List.of(player("jy",40,0,3,"ALIVE")));
        assertEquals(List.of(), StateChange.between(null,current,"jy"));
        assertEquals(List.of(), StateChange.between(current,current,"jy"));
    }

    @Test void actualMonsterAndPlayerDifferencesHaveStableOrderAndImmutableResult() {
        var before = new StateChange.Snapshot(1,"ts","ONGOING",MONSTER,
                List.of(player("ts",30,0,3,"ALIVE"),player("jy",20,1,0,"ALIVE")));
        var monster = new MonsterEntry("큰괴물",74,80,10,0,MonsterAction.SWEEP);
        var after = new StateChange.Snapshot(1,"jy","ONGOING",monster,
                List.of(player("ts",28,0,0,"ALIVE"),player("jy",24,6,3,"ALIVE")));
        var expected = List.of(new StateChange(StateChange.Kind.HP_DOWN,"@MONSTER",6),
                new StateChange(StateChange.Kind.SHIELD_UP,"@MONSTER",10),
                new StateChange(StateChange.Kind.HP_DOWN,"ts",2),
                new StateChange(StateChange.Kind.HP_UP,"jy",4),
                new StateChange(StateChange.Kind.SHIELD_UP,"jy",5),
                new StateChange(StateChange.Kind.MY_TURN,"jy",0));
        assertEquals(expected,StateChange.between(before,after,"jy"));
        assertEquals(expected,StateChange.between(before,after,"jy"));
        assertThrows(UnsupportedOperationException.class,()->StateChange.between(before,after,"jy").clear());
        assertEquals(80,before.monster().hp());
        assertEquals(20,before.players().get(1).hp());
    }

    @Test void samePlayerInNextRoundIsNewTurnButRepeatedStateOrEndedBattleIsNot() {
        var players=List.of(player("jy",40,0,3,"ALIVE"));
        var before=new StateChange.Snapshot(1,"jy","ONGOING",MONSTER,players);
        var after=new StateChange.Snapshot(2,"jy","ONGOING",MONSTER,players);
        assertEquals(List.of(new StateChange(StateChange.Kind.MY_TURN,"jy",0)),StateChange.between(before,after,"jy"));
        assertEquals(List.of(),StateChange.between(before,after,null));
        var ended=new StateChange.Snapshot(2,"","DEFEAT",MONSTER,players);
        assertEquals(List.of(),StateChange.between(before,ended,"jy"));
    }

    @Test void matchesByNicknameAndDoesNotTreatNewPlayersOrLostShieldAsDamage() {
        var before=new StateChange.Snapshot(1,"ts","ONGOING",MONSTER,
                List.of(player("ts",30,6,3,"ALIVE"),player("jy",20,0,0,"ALIVE")));
        var after=new StateChange.Snapshot(1,"ts","ONGOING",MONSTER,
                List.of(player("jy",24,0,0,"ALIVE"),player("ts",30,0,3,"ALIVE"),player("new",40,0,0,"ALIVE")));
        assertEquals(List.of(new StateChange(StateChange.Kind.HP_UP,"jy",4)),StateChange.between(before,after,"jy"));
    }

    @Test void captureKeepsOldValuesWhenBattleViewReceivesNewState() {
        var players=new ArrayList<>(List.of(player("jy",40,0,3,"ALIVE")));
        var snapshot=new StateChange.Snapshot(1,"jy","ONGOING",MONSTER,players);
        players.clear();
        assertEquals(1,snapshot.players().size());
        var battle=view("jy","jy","ONGOING",snapshot.players(),List.of());
        var old=StateChange.Snapshot.capture(battle);
        battle.accept(Message.battleState(1,"jy",50000,"ONGOING",MONSTER,List.of(player("jy",32,0,3,"ALIVE"))));
        assertEquals(40,old.players().getFirst().hp());
        assertEquals(List.of(new StateChange(StateChange.Kind.HP_DOWN,"jy",8)),
                StateChange.between(old,StateChange.Snapshot.capture(battle),"jy"));
        assertNull(StateChange.Snapshot.capture(new chiikawa.client.BattleView()));
    }
}
