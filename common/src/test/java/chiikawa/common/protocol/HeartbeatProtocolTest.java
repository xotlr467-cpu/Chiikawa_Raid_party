package chiikawa.common.protocol;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HeartbeatProtocolTest {
    private final MessageCodec codec = new MessageCodec();
    @ParameterizedTest @ValueSource(strings = {"0", "000123", "9223372036854775807"})
    void roundTripPreservesToken(String token) {
        assertEquals("PING token=" + token, codec.encode(Message.ping(token)));
        assertEquals(Message.pong(token), codec.decode("PONG token=" + token));
    }
    @ParameterizedTest @ValueSource(strings = {"PING", "PING token=", "PING token=-1", "PING token=+1",
            "PING token=1.0", "PING token=9223372036854775808", "PONG token=x", "PING token=１"})
    void rejectsInvalidToken(String line) {
        assertThrows(MessageFormatException.class, () -> codec.decode(line));
    }
    @Test void lengthUnknownKeysAndVersion() {
        String prefix = "PING token=42|future=";
        assertEquals(Message.ping("42"), codec.decode(prefix + "a".repeat(1024 - prefix.length())));
        assertThrows(MessageFormatException.class, () -> codec.decode(prefix + "a".repeat(1025 - prefix.length())));
        assertEquals(10, Protocol.VERSION);
        assertThrows(IllegalArgumentException.class, () -> new HeartbeatSettings(10, 10));
    }
}
