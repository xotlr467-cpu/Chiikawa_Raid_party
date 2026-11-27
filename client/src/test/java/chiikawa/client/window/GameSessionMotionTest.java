package chiikawa.client.window;

import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RejectCode;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.client.window.WindowBattleFixtures.*;

class GameSessionMotionTest {
    private final GameSession session = new GameSession(new Outbox() {
        public void connect(String host, int port, Message first) {}
        public void send(Message message) {}
        public void close() {}
    });

    private void enter() {
        session.accept(Message.welcome("jy"));
        session.accept(Message.battleState(1, "jy", 60000, "ONGOING", MONSTER,
                List.of(player("jy", 40, 0, 3, "ALIVE"))));
    }

    @Test void onlyConfirmedLogsAnimateAndAreConsumedOnceAcrossChatAndStateRefresh() {
        enter();
        session.playCard("missing");
        session.accept(Message.reject("PLAY", RejectCode.NOT_YOUR_TURN));
        assertTrue(session.takeMotions().isEmpty());
        session.accept(Message.battleLog("jy", "KONG+", List.of()));
        session.accept(Message.chatMessage("jy", "hello"));
        assertEquals(List.of(new MotionEvent("jy", CharacterMotion.ATTACK)), session.takeMotions());
        assertTrue(session.takeMotions().isEmpty());
        session.accept(Message.hand(List.of()));
        assertTrue(session.takeMotions().isEmpty());
    }

    @Test void newBattleAndDisconnectDiscardOldEvents() {
        enter();
        session.accept(Message.battleLog("jy", "KONG", List.of()));
        session.accept(Message.runLog(chiikawa.common.protocol.RunEntries.LogEvent.MOVE, "f1n1", "BATTLE"));
        assertTrue(session.takeMotions().isEmpty());
        session.accept(Message.battleLog("jy", "KONG", List.of()));
        session.disconnected();
        assertTrue(session.takeMotions().isEmpty());
    }
}
