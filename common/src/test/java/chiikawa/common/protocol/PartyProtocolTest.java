package chiikawa.common.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.RunEntries.MemberState;
import chiikawa.common.protocol.RunEntries.PartyMember;
import chiikawa.common.protocol.RunEntries.Vote;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 013 contracts/map-party-protocol.md: RUN_STATE의 선택 항목 party. */
class PartyProtocolTest {

    private final MessageCodec codec = new MessageCodec();

    private static final List<PartyMember> PARTY = List.of(
            new PartyMember("태식", 19, 30, MemberState.ACTIVE),
            new PartyMember("지용", 0, 28, MemberState.DOWN),
            new PartyMember("모모", 12, 32, MemberState.LEFT));

    private static Message oldState() {
        return Message.runState(RunPhase.VOTE, 2, "2-1", List.of("1-1", "2-1"), List.of("3-1"),
                List.of(new Vote("태식", "3-1")), List.of(), 17350, 4);
    }

    private static Message newState() {
        return Message.runState(RunPhase.VOTE, 2, "2-1", List.of("1-1", "2-1"), List.of("3-1"),
                List.of(new Vote("태식", "3-1")), List.of(), 17350, 4, PARTY);
    }

    @Test
    void 동료_HP는_예전_줄_끝에_붙는다() {
        String old = codec.encode(oldState());
        String line = codec.encode(newState());
        assertEquals(old + "|party=태식:19:30:ACTIVE,지용:0:28:DOWN,모모:12:32:LEFT", line);
        assertEquals(newState(), codec.decode(line));
        assertEquals(PARTY, PartyMember.decodeList(codec.decode(line).field(Message.PARTY).orElseThrow()));
    }

    @Test
    void 예전_서버의_줄에는_항목이_없다() {
        Message decoded = codec.decode(codec.encode(oldState()));
        assertFalse(decoded.field(Message.PARTY).isPresent());
        assertEquals(oldState(), decoded);
    }

    @Test
    void 예전_클라이언트는_모르는_항목을_버리면_예전과_같은_상태를_읽는다() {
        // 예전 MessageCodec은 RUN_STATE에서 9개 키만 남긴다 (001의 모르는 키 무시 규칙).
        var fields = new LinkedHashMap<>(codec.decode(codec.encode(newState())).fields());
        fields.keySet().retainAll(oldState().fields().keySet());
        assertEquals(oldState(), new Message(MessageType.RUN_STATE, fields));
    }

    @Test
    void 빈_동료_목록도_쓸_수_있다() {
        Message empty = Message.runState(RunPhase.VOTE, 0, Message.START, List.of(), List.of("1-1"),
                List.of(), List.of(), 20000, 0, List.of());
        assertTrue(codec.encode(empty).endsWith("|party="));
        assertEquals(List.of(), PartyMember.decodeList(codec.decode(codec.encode(empty)).field(Message.PARTY).orElseThrow()));
    }

    @Test
    void 맞지_않는_값은_받지_않는다() {
        assertThrows(IllegalArgumentException.class, () -> PartyMember.decode("태식:31:30:ACTIVE"));
        assertThrows(IllegalArgumentException.class, () -> PartyMember.decode("태식:-1:30:ACTIVE"));
        assertThrows(IllegalArgumentException.class, () -> PartyMember.decode("태식:0:0:DOWN"));
        assertThrows(IllegalArgumentException.class, () -> PartyMember.decode("태식:0:30:ACTIVE"));
        assertThrows(IllegalArgumentException.class, () -> PartyMember.decode("태식:5:30:DOWN"));
        assertThrows(IllegalArgumentException.class, () -> PartyMember.decode("태식:5:30:ALIVE"));
        assertThrows(IllegalArgumentException.class, () -> PartyMember.decode("태식:5:30"));
        assertThrows(IllegalArgumentException.class, () -> PartyMember.decode("태식:x:30:ACTIVE"));
        assertEquals(new PartyMember("태식", 0, 30, MemberState.LEFT), PartyMember.decode("태식:0:30:LEFT"));
    }

    @Test
    void 가장_긴_판_상태도_한_줄_안에_들어간다() {
        // 12자 한글 닉네임 3명, 지나온 길 5칸, 고를 칸 3개, 세 명 모두 투표·대기, 세 자리 HP. 실제로는 투표와 대기가 같이 오지 않는다.
        List<String> names = List.of("가나다라마바사아자차카타", "타카차자아사바마라다나가", "하하하하하하하하하하하하");
        for (String name : names) {
            assertEquals(name, Protocol.normalizeNickname(name).orElseThrow());
        }
        List<Vote> votes = names.stream().map(name -> new Vote(name, "9-9")).toList();
        List<PartyMember> party = names.stream().map(name -> new PartyMember(name, 999, 999, MemberState.ACTIVE)).toList();
        Message state = Message.runState(RunPhase.VOTE, 9, "9-9", List.of("1-1", "2-1", "3-1", "4-1", "5-1"),
                List.of("9-1", "9-2", "9-3"), votes, names, Long.MAX_VALUE, Integer.MAX_VALUE, party);
        String line = codec.encode(state);
        int bytes = line.getBytes(StandardCharsets.UTF_8).length;
        assertTrue(bytes <= Protocol.MAX_LINE_BYTES, bytes + " bytes: " + line);
        assertTrue(bytes < 700, "여유: " + bytes);
        assertEquals(state, codec.decode(line));
    }
}
