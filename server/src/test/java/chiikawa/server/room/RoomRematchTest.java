package chiikawa.server.room;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.Protocol;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoomRematchTest {
    @Test void returnKeepsSeatsAndCharactersButClearsAllReadyWithoutAutoStart() {
        var room = new Room();
        for (int i=0;i<3;i++) {
            room.join(false,Integer.toString(Protocol.VERSION),"p"+i);
            room.select("p"+i,Character.values()[i].name());
        }
        for (int i=0;i<3;i++) room.ready("p"+i);
        assertEquals(RoomPhase.WAITING,room.phase());
        room.start("p0");
        assertEquals(RoomPhase.IN_GAME,room.phase());
        var before=room.players();
        room.returnToLobby();
        assertEquals(RoomPhase.WAITING,room.phase());
        for (int i=0;i<3;i++) {
            assertEquals(before.get(i).nickname(),room.players().get(i).nickname());
            assertEquals(before.get(i).character(),room.players().get(i).character());
            assertFalse(room.players().get(i).ready());
            assertEquals(i+1,room.joinOrderOf("p"+i));
        }
        room.ready("p0");
        assertEquals(RoomPhase.WAITING,room.phase());
        room.ready("p1"); room.ready("p2");
        assertEquals(RoomPhase.WAITING,room.phase());
        assertEquals("p0",room.leader().orElseThrow());
        room.start("p0");
        assertEquals(RoomPhase.IN_GAME,room.phase());
    }
}
