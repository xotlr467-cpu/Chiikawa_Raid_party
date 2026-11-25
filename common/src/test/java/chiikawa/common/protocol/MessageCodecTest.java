package chiikawa.common.protocol;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class MessageCodecTest {
    private final MessageCodec codec = new MessageCodec();

    @ParameterizedTest
    @ValueSource(strings = {
        "HELLO version=4|nickname=태식", "SELECT character=USAGI", "READY", "UNREADY", "LEAVE",
        "WELCOME nickname=태식", "ROOM_STATE phase=WAITING|players=태식:USAGI:READY,지용:-:WAIT",
        "GAME_START players=태식:USAGI:READY,지용:CHIIKAWA:READY",
        "REJECT request=SELECT|code=CHARACTER_TAKEN|message=이미 선택된 캐릭터입니다",
        "ROOM_STATE phase=WAITING|players="
    })
    void examplesRoundTrip(String line) {
        assertEquals(line, codec.encode(codec.decode(line)));
    }

    @Test void acceptsLineEndings() {
        for (String suffix : List.of("\r", "\n", "\r\n")) {
            assertEquals(Message.ready(), codec.decode("READY" + suffix));
        }
    }

    @Test void ignoresUnknownKeysAndPreservesEqualsInValues() {
        assertEquals(Message.hello("태식"), codec.decode("HELLO version=4|future=x|nickname=태식"));
        assertEquals("a=b", codec.decode("REJECT request=SELECT|code=BAD_FORMAT|message=a=b")
                .field(Message.MESSAGE).orElseThrow());
        assertEquals(List.of(), PlayerEntry.decodeList(codec.decode("ROOM_STATE phase=WAITING|players=")
                .field(Message.PLAYERS).orElseThrow()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ready", "READY ", "HELLO  version=1", "HELLO version", "HELLO =1",
        "HELLO version=1|", "HELLO version=1|version=2", "READY\nLEAVE", "READY\rLEAVE"})
    void malformedLinesAreRejected(String line) {
        assertThrows(MessageFormatException.class, () -> codec.decode(line));
    }

    @Test void unknownCommandIsDistinct() {
        assertThrows(UnknownCommandException.class, () -> codec.decode("FUTURE"));
    }

    @Test void limitsUtf8BytesRatherThanCharacters() {
        String prefix = "REJECT message=";
        String atLimit = prefix + "가".repeat(336) + "a";
        assertEquals(1024, atLimit.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(atLimit, codec.encode(codec.decode(atLimit)));
        assertThrows(MessageFormatException.class, () -> codec.decode(atLimit + "a"));
        assertThrows(MessageFormatException.class, () -> codec.encode(
                new Message(MessageType.REJECT, Map.of("message", "가".repeat(400)))));
    }

    @Test void encoderRejectsDelimiterInjection() {
        for (String value : List.of("a|b", "a\nb", "a\rb")) {
            assertThrows(MessageFormatException.class, () -> codec.encode(Message.welcome(value)));
        }
    }
}
