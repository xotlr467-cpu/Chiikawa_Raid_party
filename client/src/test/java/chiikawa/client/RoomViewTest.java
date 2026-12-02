package chiikawa.client;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoomViewTest {
    @Test void storesServerSnapshotWithoutPredictingChanges() {
        RoomView view = new RoomView();
        view.accept(Message.welcome("지용"));
        List<PlayerEntry> players = List.of(new PlayerEntry("태식", Character.USAGI, true),
                new PlayerEntry("지용", null, false));
        view.accept(Message.roomState("WAITING", players));
        assertEquals("지용", view.nickname());
        assertEquals("WAITING", view.phase());
        assertEquals(players, view.players());
        view.accept(Message.ready());
        assertEquals(players, view.players());
        assertThrows(UnsupportedOperationException.class, () -> view.players().clear());
        view.accept(Message.roomState("IN_GAME", List.of(players.getFirst())));
        assertEquals("IN_GAME", view.phase());
        assertEquals(List.of(players.getFirst()), view.players());
    }

    @Test void malformedSnapshotDoesNotPartiallyReplaceState() {
        RoomView view = new RoomView();
        List<PlayerEntry> players = List.of(new PlayerEntry("지용", null, false));
        view.accept(Message.roomState("WAITING", players));
        assertThrows(IllegalArgumentException.class, () -> view.accept(new Message(
                chiikawa.common.protocol.MessageType.ROOM_STATE,
                java.util.Map.of("phase", "IN_GAME", "players", "invalid"))));
        assertEquals("WAITING", view.phase());
        assertEquals(players, view.players());
    }

    @Test void leaderComesFromServerAndMustBeInRoster() {
        RoomView view = new RoomView();
        view.accept(Message.welcome("지용"));
        List<PlayerEntry> players = List.of(new PlayerEntry("태식", Character.USAGI, true),
                new PlayerEntry("지용", Character.CHIIKAWA, true));
        view.accept(Message.roomState("WAITING", players, "태식"));
        assertEquals("태식", view.leader());
        assertFalse(view.isLeader());
        assertFalse(view.canStart());
        view.accept(Message.roomState("WAITING", players, "지용"));
        assertTrue(view.isLeader());
        assertTrue(view.canStart());
        view.accept(Message.roomState("IN_GAME", players, "지용"));
        assertFalse(view.canStart());
        assertThrows(IllegalArgumentException.class, () -> view.accept(Message.roomState("WAITING", players, "없음")));
        assertThrows(IllegalArgumentException.class, () -> view.accept(Message.roomState("WAITING", players, "")));
        assertThrows(IllegalArgumentException.class, () -> view.accept(new Message(
                chiikawa.common.protocol.MessageType.ROOM_STATE,
                java.util.Map.of("phase", "WAITING", "players", "태식:USAGI:READY"))));
        assertEquals("지용", view.leader());
    }
}
