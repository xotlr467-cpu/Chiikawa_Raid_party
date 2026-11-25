package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import org.junit.jupiter.api.Test;

class GameSessionHeartbeatTest {
    @Test void latencyChangesOnlyLatencyAndResetsWhenReturningToConnect() {
        var outbox = new GameSessionTest.FakeOutbox(); var session = new GameSession(outbox);
        assertTrue(session.lastRttMs().isEmpty());
        session.accept(Message.welcome("ts"));
        session.accept(Message.chatMessage("ts", "안녕"));
        var room = session.room(); var battle = session.battle(); var run = session.run();
        var notice = session.notice();
        session.latencyMeasured(32);
        assertEquals(32, session.lastRttMs().orElseThrow());
        assertSame(room, session.room()); assertSame(battle, session.battle()); assertSame(run, session.run());
        assertEquals(notice, session.notice()); assertEquals(1, session.chatReceived());
        assertTrue(outbox.sent.isEmpty());
        session.leave(); assertTrue(session.lastRttMs().isEmpty());
        session.latencyMeasured(99); assertTrue(session.lastRttMs().isEmpty());
        session.accept(Message.welcome("ts")); session.latencyMeasured(700);
        assertEquals(700, session.lastRttMs().orElseThrow());
        session.disconnected(); assertTrue(session.lastRttMs().isEmpty());
    }
}
