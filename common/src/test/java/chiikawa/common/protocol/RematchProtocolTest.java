package chiikawa.common.protocol;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RematchProtocolTest {
    @Test void versionAndRejectionAreExplicit() {
        assertEquals(10, Protocol.VERSION);
        assertEquals("경기가 끝난 뒤 다시 할 수 있습니다", RejectCode.NOT_FINISHED.defaultMessage());
    }
    @Test void rematchAndConsensusRoundTrip() {
        var codec = new MessageCodec();
        assertEquals("REMATCH", codec.encode(Message.rematch()));
        assertEquals(Message.rematch(), codec.decode("REMATCH ignored=value"));
        var state = Message.rematchState(List.of("지용"), List.of("태식", "손님"));
        assertEquals("REMATCH_STATE ready=지용|waiting=태식,손님", codec.encode(state));
        assertEquals(state, codec.decode(codec.encode(state)));
        var empty = Message.rematchState(List.of(), List.of());
        assertEquals(empty, codec.decode(codec.encode(empty)));
    }
}
