package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RejectCode;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ResumeSessionTest {
    private static final String TOKEN = "a".repeat(64);
    private final GameSessionTest.FakeOutbox outbox = new GameSessionTest.FakeOutbox();
    private long nanos;
    private final GameSession session = new GameSession(outbox, () -> nanos);

    private void connect() {
        session.connect("localhost", "5001", "태식");
    }

    private void welcome(String phase) {
        session.accept(Message.welcome("태식").withField(Message.SESSION, TOKEN));
        session.accept(Message.roomState(phase, List.of(new PlayerEntry("태식", Character.USAGI, true))));
    }

    private void drop() {
        connect();
        assertEquals(Message.helloWithResume("태식"), outbox.sent.getLast());
        welcome("IN_GAME");
        session.accept(GameSessionTest.battleState("태식"));
        assertTrue(session.canAct());
        session.disconnected();
        assertEquals(ScreenState.CONNECT, session.screen());
        assertFalse(session.canAct());
        assertEquals(Protocol.RESUME_SECONDS, seconds());
    }

    private long seconds() {
        return session.resumeSeconds("localhost", "5001", "태식");
    }

    @Test
    void reconnectsWithTokenAndOnlyUsesNewBattleState() {
        drop();
        connect();
        assertEquals(Message.resumeHello("태식", TOKEN), outbox.sent.getLast());
        welcome("IN_GAME");
        assertEquals(ScreenState.LOBBY, session.screen());
        session.accept(GameSessionTest.battleState("친구"));
        assertEquals(ScreenState.BATTLE, session.screen());
        assertFalse(session.canAct());
        assertEquals(0, seconds());
    }

    @Test
    void changingEndpointOrNicknameNeverSendsToken() {
        drop();
        assertEquals(0, session.resumeSeconds("localhost", "5002", "태식"));
        assertEquals(0, session.resumeSeconds("localhost", "5001", "다른이"));
        session.connect("elsewhere", "5001", "태식");
        assertEquals(Message.helloWithResume("태식"), outbox.sent.getLast());
        session.connectFailed("elsewhere", 5001);
        assertEquals(0, seconds());
    }

    @Test
    void networkRetriesDoNotExtendDeadline() {
        drop();
        connect();
        session.connectFailed("localhost", 5001);
        nanos = TimeUnit.SECONDS.toNanos(Protocol.RESUME_SECONDS) - 1;
        assertEquals(1, seconds());
        connect();
        session.disconnected();
        assertEquals(1, seconds());
        nanos++;
        assertEquals(0, seconds());
        connect();
        assertEquals(Message.helloWithResume("태식"), outbox.sent.getLast());
    }

    @Test
    void aSlowDisconnectOnServerAllowsRetryWithOriginalDeadline() {
        drop();
        connect();
        nanos += TimeUnit.SECONDS.toNanos(5);
        session.accept(Message.reject("HELLO", RejectCode.RESUME_BUSY));
        assertEquals(1, outbox.closed);
        assertEquals(Protocol.RESUME_SECONDS - 5, seconds());
        connect();
        assertEquals(Message.resumeHello("태식", TOKEN), outbox.sent.getLast());
    }

    @Test
    void invalidTokenClosesConnectionAndAllowsFreshLogin() {
        drop();
        connect();
        session.accept(Message.reject("HELLO", RejectCode.RESUME_INVALID));
        assertEquals(1, outbox.closed);
        assertEquals(0, seconds());
        connect();
        assertEquals(Message.helloWithResume("태식"), outbox.sent.getLast());
    }

    @Test
    void lobbyDisconnectAndExplicitLeaveDoNotResume() {
        connect();
        welcome("WAITING");
        session.disconnected();
        assertEquals(0, seconds());
        connect();
        welcome("IN_GAME");
        session.leave();
        assertEquals(Message.leave(), outbox.sent.getLast());
        assertEquals(0, seconds());
    }
}
