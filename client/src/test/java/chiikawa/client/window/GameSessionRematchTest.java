package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.*;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.client.window.WindowBattleFixtures.*;

class GameSessionRematchTest {
    final List<Message> sent=new ArrayList<>();
    int closed;
    final GameSession session=new GameSession(new Outbox() {
        public void connect(String host,int port,Message first){sent.add(first);}
        public void send(Message message){sent.add(message);}
        public void close(){closed++;}
    });
    Message room(String phase,boolean ready) {
        return Message.roomState(phase,List.of(new PlayerEntry("jy",Character.CHIIKAWA,ready),new PlayerEntry("ts",Character.USAGI,ready)));
    }
    void result() {
        session.accept(Message.welcome("jy")); session.accept(room("IN_GAME",true));
        session.accept(Message.battleState(3,"jy",50000,"ONGOING",MONSTER,List.of(player("jy",20,0,3,"ALIVE"))));
        session.accept(Message.hand(List.of(new HandCard("c1",CardKind.GUARD))));
        session.accept(Message.battleLog("jy","TIMEOUT",List.of()));
        session.accept(Message.battleEnd("DEFEAT"));
        session.accept(Message.runState(RunPhase.DEFEAT,3,"3-1",List.of("1-1","2-1","3-1"),List.of(),List.of(),List.of(),0,8));
    }
    @Test void requestIsGuardedAndWaitsForServerWithoutClosingConnection() {
        session.rematch(); assertTrue(sent.isEmpty());
        result(); assertTrue(session.canRematch()); session.rematch(); session.rematch();
        assertEquals(List.of(Message.rematch()),sent); assertEquals(0,closed);
        assertEquals(ScreenState.RESULT,session.screen()); assertTrue(session.rematchPending());
        assertEquals(20,session.battle().players().getFirst().hp());
        session.accept(Message.rematchState(List.of("jy"),List.of("ts")));
        assertEquals(List.of("ts"),session.rematchWaiting()); assertFalse(session.canRematch());
        assertFalse(session.rematchPending()); assertEquals(1,session.battle().logs().size());
    }
    @Test void waitingApprovalClearsRoundStateButKeepsIdentityAndAllowsNewGame() {
        result(); session.rematch(); session.accept(room("WAITING",false));
        assertEquals(ScreenState.LOBBY,session.screen()); assertEquals("jy",session.room().nickname());
        assertEquals(Character.CHIIKAWA,session.me().orElseThrow().character());
        assertFalse(session.me().orElseThrow().ready());
        assertEquals("jy",session.battle().nickname()); assertEquals(0,session.battle().round());
        assertTrue(session.battle().hand().isEmpty()); assertTrue(session.battle().logs().isEmpty());
        assertTrue(session.run().phase().isEmpty()); assertTrue(session.rematchWaiting().isEmpty());
        assertTrue(session.notice().isEmpty()); assertTrue(session.targetSelection().isEmpty());
        assertTrue(session.takeChanges().isEmpty()); assertFalse(session.choicePending());
        session.ready(); assertEquals(Message.ready(),sent.getLast());
        session.accept(Message.runState(RunPhase.VOTE,0,"START",List.of(),List.of("1-1"),List.of(),List.of(),20000,0));
        assertEquals(ScreenState.MAP,session.screen()); assertEquals(0,closed);
    }
    @Test void rejectionAllowsRetryAndDisconnectClearsConsent() {
        result(); session.rematch();
        session.accept(Message.reject(MessageType.REMATCH,RejectCode.NOT_FINISHED));
        assertTrue(session.canRematch()); assertEquals(ScreenState.RESULT,session.screen());
        session.rematch(); assertEquals(2,sent.size());
        session.accept(Message.rematchState(List.of("jy"),List.of("ts")));
        session.disconnected(); assertTrue(session.rematchWaiting().isEmpty());
        assertFalse(session.rematchPending()); assertFalse(session.canRematch());
    }
}
