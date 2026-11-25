package chiikawa.common.protocol;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResultStatsTest {
    final MessageCodec codec = new MessageCodec();
    @Test void threeLongestRowsRoundTripAndFit() {
        var rows = List.of(max("가".repeat(12)), max("나".repeat(12)), max("다".repeat(12)));
        var stats = new ResultStats(rows, 1, 2, 3);
        String line = codec.encode(stats.toMessage());
        assertEquals(390, line.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(stats, ResultStats.fromMessage(codec.decode(line)));
    }
    @Test void exactByteBoundaryAndUnknownKeys() {
        var stats = new ResultStats(List.of(max("가")), 1, 1, 1);
        String line = codec.encode(stats.toMessage()) + "|extra=";
        String boundary = line + "x".repeat(1024 - line.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(stats, ResultStats.fromMessage(codec.decode(boundary)));
        assertThrows(MessageFormatException.class, () -> codec.decode(boundary + "x"));
        var fields = new java.util.LinkedHashMap<>(stats.toMessage().fields());
        fields.put("extra", boundary.substring(line.length()));
        assertEquals(1024, codec.encode(new Message(MessageType.RUN_STATS, fields)).getBytes(StandardCharsets.UTF_8).length);
        fields.put("extra", fields.get("extra") + "x");
        assertThrows(MessageFormatException.class, () -> codec.encode(new Message(MessageType.RUN_STATS, fields)));
    }
    @Test void rejectsMalformedRowsAndLeaders() {
        for (String row : List.of("가:WAIT:0:0:0:0:0:0", "가:ACTIVE:-1:0:0:0:0:0",
                "가:LEFT:2147483648:0:0:0:0:0", "가:ACTIVE:0:0", "!:ACTIVE:0:0:0:0:0:0")) {
            String line = "RUN_STATS players=" + row + "|damageLeader=0|shieldLeader=0|healLeader=0";
            assertThrows(IllegalArgumentException.class, () -> ResultStats.fromMessage(codec.decode(line)));
        }
        assertThrows(IllegalArgumentException.class, () -> new ResultStats(List.of(max("가")), 2, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new ResultStats(List.of(max("가"), max("가")), 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new ResultStats(List.of(), 0, 0, 0));
    }
    static ResultStats.Row max(String name) {
        int m = Integer.MAX_VALUE;
        return new ResultStats.Row(name, false, m, m, m, m, m, m);
    }
}
