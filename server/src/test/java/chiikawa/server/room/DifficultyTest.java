package chiikawa.server.room;

import chiikawa.common.model.Difficulty;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.Protocol;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DifficultyTest {
    @Test void onlyLeaderCanChangeBeforeStart() {
        var room = new Room();
        room.join(false, String.valueOf(Protocol.VERSION), "가");
        room.join(false, String.valueOf(Protocol.VERSION), "나");
        room.setDifficulty("나", "HARD");
        room.setDifficulty("가", "UNKNOWN");
        assertEquals(Difficulty.NORMAL, room.difficulty());
        var result = assertInstanceOf(RoomResult.Accepted.class, room.setDifficulty("가", "EXTREME"));
        assertEquals("EXTREME", result.toAll().get(0).field(Message.DIFFICULTY).orElseThrow());
        room.select("가", "CHIIKAWA");
        room.select("나", "USAGI");
        room.ready("가");
        room.ready("나");
        assertInstanceOf(RoomResult.Accepted.class, room.start("가"));
        room.setDifficulty("가", "EASY");
        assertEquals(Difficulty.EXTREME, room.difficulty());
        room.returnToLobby();
        assertEquals(Difficulty.EXTREME, room.difficulty());
    }
}
