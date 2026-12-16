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
        "HELLO version=10|nickname=태식", "SELECT character=USAGI", "READY", "UNREADY", "START", "LEAVE",
        "WELCOME nickname=태식", "ROOM_STATE phase=WAITING|players=태식:USAGI:READY,지용:-:WAIT|leader=태식",
        "GAME_START players=태식:USAGI:READY,지용:CHIIKAWA:READY",
        "REJECT request=SELECT|code=CHARACTER_TAKEN|message=이미 선택된 캐릭터입니다",
        "ROOM_STATE phase=WAITING|players=|leader="
    })
    void examplesRoundTrip(String line) {
        assertEquals(line, codec.encode(codec.decode(line)));
    }

    @Test void leaderStartProtocolV5() {
        assertEquals(10, Protocol.VERSION);
        assertEquals("START", codec.encode(Message.start()));
        assertEquals(Message.start(), codec.decode("START future=x"));
        assertTrue(MessageType.START.isFromClient());
        assertEquals("ROOM_STATE phase=WAITING|players=태식:-:WAIT,지용:-:WAIT|leader=태식",
                codec.encode(Message.roomState("WAITING", List.of(new PlayerEntry("태식", null, false),
                        new PlayerEntry("지용", null, false)))));
        assertEquals("REJECT request=START|code=NOT_LEADER|message=방장만 게임을 시작할 수 있습니다",
                codec.encode(Message.reject(MessageType.START, RejectCode.NOT_LEADER)));
        assertEquals("REJECT request=START|code=NOT_ALL_READY|message=모든 참가자가 캐릭터를 고르고 준비해야 시작할 수 있습니다",
                codec.encode(Message.reject(MessageType.START, RejectCode.NOT_ALL_READY)));
    }

    @Test void acceptsLineEndings() {
        for (String suffix : List.of("\r", "\n", "\r\n")) {
            assertEquals(Message.ready(), codec.decode("READY" + suffix));
        }
    }

    @Test void ignoresUnknownKeysAndPreservesEqualsInValues() {
        assertEquals(Message.hello("태식"), codec.decode("HELLO version=10|future=x|nickname=태식"));
        assertEquals("a=b", codec.decode("REJECT request=SELECT|code=BAD_FORMAT|message=a=b")
                .field(Message.MESSAGE).orElseThrow());
        assertEquals(List.of(), PlayerEntry.decodeList(codec.decode("ROOM_STATE phase=WAITING|players=|leader=")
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
