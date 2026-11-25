package chiikawa.common.protocol;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ChatMessageTest {
    private final MessageCodec codec = new MessageCodec();

    @Test void roundTripAndDirection() {
        assertEquals("CHAT text=안녕 = 좋아,:!", codec.encode(Message.chat("안녕 = 좋아,:!")));
        var received = Message.chatMessage("태식", "회복 필요해");
        assertEquals(received, codec.decode(codec.encode(received)));
        assertTrue(MessageType.CHAT.isFromClient());
        assertFalse(MessageType.CHAT_MESSAGE.isFromClient());
        assertEquals(Message.chat("안녕"), codec.decode("CHAT text=안녕|nickname=위조"));
    }

    @Test void maximumUnicodeFitsWireLimit() {
        String text = "😀".repeat(200);
        assertNull(ChatRules.validate(text));
        String wire = codec.encode(Message.chatMessage("가".repeat(12), text));
        assertTrue(wire.getBytes(StandardCharsets.UTF_8).length <= Protocol.MAX_LINE_BYTES);
        assertEquals(text, codec.decode(wire).fields().get(Message.TEXT));
        assertEquals(RejectCode.CHAT_TOO_LONG, ChatRules.validate(text + "가"));
    }

    @ParameterizedTest @ValueSource(strings = {"", "   ", "　"})
    void blankIsRejected(String text) { assertEquals(RejectCode.CHAT_EMPTY, ChatRules.validate(text)); }

    @ParameterizedTest @ValueSource(strings = {"a|b", "a\nb", "a\rb", "a\tb", "a\u001bb", "a\u0000b"})
    void controlsAndDelimiterAreRejected(String text) {
        assertEquals(RejectCode.BAD_FORMAT, ChatRules.validate(text));
    }

    @Test void missingAndDuplicateFields() {
        assertEquals(RejectCode.BAD_FORMAT, ChatRules.validate(null));
        assertThrows(MessageFormatException.class, () -> codec.decode("CHAT text=a|text=b"));
        assertThrows(MessageFormatException.class, () -> codec.decode("CHAT text=a|b"));
        assertThrows(MessageFormatException.class, () -> codec.encode(Message.chat("a|b")));
        assertEquals("안녕", ChatRules.normalize("  안녕　"));
    }
}
