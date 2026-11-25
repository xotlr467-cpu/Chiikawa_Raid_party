package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import chiikawa.common.model.Character;
import chiikawa.common.model.RunPhase;
import java.util.List;
import org.junit.jupiter.api.Test;

class GameSessionStatsTest {
    final GameSession session = new GameSession(new Outbox() {
        public void connect(String host, int port, Message first) { }
        public void send(Message message) { }
        public void close() { }
    });
    final ResultStats stats = new ResultStats(List.of(new ResultStats.Row("가", false, 4, 2, 1, 0, 1, 1)), 1, 1, 0);
    void result() {
        session.accept(Message.welcome("가"));
        session.accept(Message.roomState("IN_GAME", List.of(new PlayerEntry("가", Character.USAGI, true))));
        session.accept(stats.toMessage());
        session.accept(Message.runState(RunPhase.DEFEAT, 1, "1-1", List.of("1-1"), List.of(), List.of(), List.of(), 0, 3));
    }
    @Test void resultHasStatsAndRematchClearsThem() {
        result(); assertEquals(ScreenState.RESULT, session.screen()); assertEquals(stats, session.run().stats().orElseThrow());
        session.accept(Message.roomState("WAITING", List.of(new PlayerEntry("가", Character.USAGI, false))));
        assertEquals(ScreenState.LOBBY, session.screen()); assertTrue(session.run().stats().isEmpty());
    }
    @Test void disconnectAndLeaveClearStats() {
        result(); session.disconnected(); assertTrue(session.run().stats().isEmpty());
        result(); session.leave(); assertTrue(session.run().stats().isEmpty());
    }
}
