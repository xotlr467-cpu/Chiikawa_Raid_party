package chiikawa.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RejectCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GameLoopTest {

    /** 보낸 메시지와 닫힘 여부를 기록하는 가짜 연결. */
    static final class FakeConnection implements Connection {
        final List<Message> sent = new ArrayList<>();
        boolean closed;
        CountDownLatch latch = new CountDownLatch(0);

        @Override
        public synchronized void send(Message message) {
            sent.add(message);
            latch.countDown();
        }

        @Override
        public synchronized void closeAfterFlush() {
            closed = true;
        }

        synchronized List<MessageType> types() {
            return sent.stream().map(Message::type).toList();
        }

        synchronized Message last() {
            return sent.get(sent.size() - 1);
        }

        synchronized void clear() {
            sent.clear();
        }
    }

    private final List<String> logs = new ArrayList<>();
    private GameLoop loop;

    @BeforeEach
    void setUp() {
        loop = new GameLoop(logs::add);
    }

    private FakeConnection joined(String nickname) {
        FakeConnection connection = new FakeConnection();
        loop.handleMessage(connection, Message.hello(nickname));
        return connection;
    }

    private static Message withoutVersion(String nickname) {
        return new Message(MessageType.HELLO, Map.of(Message.NICKNAME, nickname));
    }

    private static void assertReject(FakeConnection connection, MessageType request, RejectCode code) {
        Message reject = connection.last();
        assertEquals(Message.reject(request, code), reject);
    }

    @Test
    void 입장하면_본인에게_WELCOME_다음_ROOM_STATE() {
        FakeConnection a = joined("태식");

        assertEquals(List.of(MessageType.WELCOME, MessageType.ROOM_STATE), a.types());
        assertEquals(Message.welcome("태식"), a.sent.get(0));
        assertEquals("태식:-:WAIT", a.sent.get(1).fields().get(Message.PLAYERS));
    }

    @Test
    void 새로_들어오면_이미_있던_사람에게도_ROOM_STATE() {
        FakeConnection a = joined("태식");
        a.clear();

        FakeConnection b = joined("지용");

        assertEquals(List.of(MessageType.ROOM_STATE), a.types());
        assertEquals(List.of(MessageType.WELCOME, MessageType.ROOM_STATE), b.types());
        assertEquals("태식:-:WAIT,지용:-:WAIT", a.last().fields().get(Message.PLAYERS));
    }

    @Test
    void 거절은_요청자에게만_보낸다() {
        FakeConnection a = joined("태식");
        FakeConnection b = joined("지용");
        loop.handleMessage(a, Message.select(Character.USAGI));
        a.clear();
        b.clear();

        loop.handleMessage(b, Message.select(Character.USAGI));

        assertReject(b, MessageType.SELECT, RejectCode.CHARACTER_TAKEN);
        assertEquals(1, b.sent.size());
        assertTrue(a.sent.isEmpty());
        assertFalse(b.closed);
    }

    @Test
    void 연결을_닫는_거절은_보낸_뒤_닫는다() {
        joined("하나");
        joined("둘");
        joined("셋");

        FakeConnection fourth = joined("넷");

        assertReject(fourth, MessageType.HELLO, RejectCode.ROOM_FULL);
        assertTrue(fourth.closed);
    }

    @Test
    void 버전이_없으면_VERSION_MISMATCH_후_닫는다() {
        FakeConnection a = new FakeConnection();
        loop.handleMessage(a, withoutVersion("태식"));

        assertReject(a, MessageType.HELLO, RejectCode.VERSION_MISMATCH);
        assertTrue(a.closed);
    }

    @Test
    void 닉네임이_겹치면_거절하고_다시_시도할_수_있다() {
        joined("태식");
        FakeConnection b = joined("태식");
        assertReject(b, MessageType.HELLO, RejectCode.NICKNAME_TAKEN);
        assertFalse(b.closed);

        loop.handleMessage(b, Message.hello("지용"));
        assertEquals(Message.welcome("지용"), b.sent.get(1));
    }

    @Test
    void 이미_입장한_연결의_HELLO는_ALREADY_JOINED() {
        FakeConnection a = joined("태식");
        loop.handleMessage(a, Message.hello("다른이름"));
        assertReject(a, MessageType.HELLO, RejectCode.ALREADY_JOINED);
    }

    @Test
    void 입장_전_요청은_NOT_JOINED() {
        FakeConnection a = new FakeConnection();

        loop.handleMessage(a, Message.select(Character.USAGI));
        assertReject(a, MessageType.SELECT, RejectCode.NOT_JOINED);
        loop.handleMessage(a, Message.ready());
        assertReject(a, MessageType.READY, RejectCode.NOT_JOINED);
        loop.handleMessage(a, Message.unready());
        assertReject(a, MessageType.UNREADY, RejectCode.NOT_JOINED);
        loop.handleMessage(a, Message.start());
        assertReject(a, MessageType.START, RejectCode.NOT_JOINED);
    }

    @Test
    void 서버가_보내는_종류를_클라이언트가_보내면_UNKNOWN_COMMAND() {
        FakeConnection a = joined("태식");
        loop.handleMessage(a, Message.welcome("태식"));
        assertReject(a, MessageType.WELCOME, RejectCode.UNKNOWN_COMMAND);
        loop.handleMessage(a, new Message(MessageType.RUN_STATE));
        assertReject(a, MessageType.RUN_STATE, RejectCode.UNKNOWN_COMMAND);
    }

    @Test
    void 판이_없을_때_투표와_선택은_거절한다() {
        FakeConnection stranger = new FakeConnection();
        loop.handleMessage(stranger, Message.vote("1-1"));
        assertReject(stranger, MessageType.VOTE, RejectCode.NOT_JOINED);
        loop.handleMessage(stranger, Message.choose("r1"));
        assertReject(stranger, MessageType.CHOOSE, RejectCode.NOT_JOINED);

        FakeConnection a = joined("태식");
        loop.handleMessage(a, Message.vote("1-1"));
        assertReject(a, MessageType.VOTE, RejectCode.NOT_VOTING);
        loop.handleMessage(a, Message.choose("r1"));
        assertReject(a, MessageType.CHOOSE, RejectCode.NOT_CHOOSING);
    }

    @Test
    void 변화_없는_요청에는_아무것도_보내지_않는다() {
        FakeConnection a = joined("태식");
        FakeConnection b = joined("지용");
        loop.handleMessage(a, Message.select(Character.USAGI));
        a.clear();
        b.clear();

        loop.handleMessage(a, Message.select(Character.USAGI));

        assertTrue(a.sent.isEmpty());
        assertTrue(b.sent.isEmpty());
    }

    @Test
    void 모두_준비해도_기다리고_방장이_START하면_모두에게_ROOM_STATE_다음_GAME_START() {
        FakeConnection a = joined("태식");
        FakeConnection b = joined("지용");
        loop.handleMessage(a, Message.select(Character.USAGI));
        loop.handleMessage(b, Message.select(Character.CHIIKAWA));
        loop.handleMessage(a, Message.ready());
        a.clear();
        b.clear();

        loop.handleMessage(b, Message.ready());
        for (FakeConnection connection : List.of(a, b)) {
            assertEquals(List.of(MessageType.ROOM_STATE), connection.types());
            assertEquals("WAITING", connection.last().fields().get(Message.PHASE));
            assertEquals("태식", connection.last().fields().get(Message.LEADER));
        }
        a.clear();
        b.clear();

        loop.handleMessage(a, Message.start());

        for (FakeConnection connection : List.of(a, b)) {
            assertEquals(List.of(MessageType.ROOM_STATE, MessageType.GAME_START), connection.types().subList(0, 2));
            assertEquals("IN_GAME", connection.sent.get(0).fields().get(Message.PHASE));
            assertEquals("태식:USAGI:READY,지용:CHIIKAWA:READY",
                    connection.sent.get(1).fields().get(Message.PLAYERS));
        }
    }

    @Test
    void LEAVE하면_남은_사람에게_ROOM_STATE_보내고_연결을_닫는다() {
        FakeConnection a = joined("태식");
        FakeConnection b = joined("지용");
        loop.handleMessage(a, Message.select(Character.USAGI));
        b.clear();

        loop.handleMessage(a, Message.leave());

        assertTrue(a.closed);
        assertEquals("지용:-:WAIT", b.last().fields().get(Message.PLAYERS));
    }

    @Test
    void 나간_연결에는_더_이상_보내지_않는다() {
        FakeConnection a = joined("태식");
        FakeConnection b = joined("지용");
        loop.handleMessage(a, Message.leave());
        a.clear();

        joined("손님");

        assertTrue(a.sent.isEmpty());
        assertEquals("지용:-:WAIT,손님:-:WAIT", b.last().fields().get(Message.PLAYERS));
    }

    @Test
    void 끊기면_방에서_빠지고_캐릭터가_풀린다() {
        FakeConnection a = joined("태식");
        FakeConnection b = joined("지용");
        loop.handleMessage(a, Message.select(Character.USAGI));
        b.clear();

        loop.handleDisconnect(a);

        assertEquals("지용:-:WAIT", b.last().fields().get(Message.PLAYERS));
        loop.handleMessage(b, Message.select(Character.USAGI));
        assertEquals("지용:USAGI:WAIT", b.last().fields().get(Message.PLAYERS));
    }

    @Test
    void 입장_전_연결이_끊기면_아무_일도_없다() {
        FakeConnection a = joined("태식");
        a.clear();

        loop.handleDisconnect(new FakeConnection());

        assertTrue(a.sent.isEmpty());
    }

    @Test
    void 같은_연결의_끊김이_두_번_와도_한_번만_처리한다() {
        FakeConnection a = joined("태식");
        FakeConnection b = joined("지용");
        loop.handleMessage(a, Message.leave());
        b.clear();

        loop.handleDisconnect(a);

        assertTrue(b.sent.isEmpty());
    }

    @Test
    void 상태가_바뀐_요청과_거절을_로그로_남긴다() {
        FakeConnection a = joined("태식");
        FakeConnection b = joined("지용");
        loop.handleMessage(a, Message.select(Character.USAGI));
        loop.handleMessage(a, Message.select(Character.USAGI)); // 변화 없음 → 로그 없음
        loop.handleMessage(b, Message.select(Character.USAGI));
        loop.handleMessage(b, Message.select(Character.CHIIKAWA));
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(a, Message.unready());
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        loop.handleMessage(b, Message.start());
        loop.handleMessage(a, Message.start());
        loop.handleMessage(b, Message.leave());
        int mapSize = chiikawa.common.protocol.RunEntries.MapNode.decodeList(a.sent.stream()
                .filter(message -> message.type() == MessageType.RUN_MAP).findFirst().orElseThrow()
                .field(Message.NODES).orElseThrow()).size();

        assertEquals(List.of(
                "[입장] 태식 (1/3)",
                "[입장] 지용 (2/3)",
                "[선택] 태식 우사기",
                "[거절] 지용 SELECT CHARACTER_TAKEN",
                "[선택] 지용 치이카와",
                "[준비] 태식",
                "[준비 취소] 태식",
                "[준비] 태식",
                "[준비] 지용",
                "[거절] 지용 START NOT_LEADER",
                "[방장 시작] 태식",
                "[시작] P1 태식-우사기, P2 지용-치이카와",
                "[판 시작] 지도 " + mapSize + "칸",
                "[퇴장] 지용 (1/3)"), logs);
    }

    @Test
    void 입장_전_거절은_연결_이름으로_남긴다() {
        loop.handleMessage(new FakeConnection(), Message.ready());
        assertEquals(List.of("[거절] 연결 READY NOT_JOINED"), logs);
    }

    @Test
    void 게임_스레드에서_작업_큐를_순서대로_처리한다() throws InterruptedException {
        FakeConnection a = new FakeConnection();
        a.latch = new CountDownLatch(3); // WELCOME, ROOM_STATE, ROOM_STATE(선택 후)
        loop.start();
        try {
            loop.submitMessage(a, Message.hello("태식"));
            loop.submitMessage(a, Message.select(Character.HACHIWARE));

            assertTrue(a.latch.await(2, TimeUnit.SECONDS));
            assertEquals("태식:HACHIWARE:WAIT", a.last().fields().get(Message.PLAYERS));
        } finally {
            loop.stop();
        }
    }

    // ---- 012 방장 시작 ----

    private FakeConnection ready(String nickname, Character character) {
        FakeConnection connection = joined(nickname);
        loop.handleMessage(connection, Message.select(character));
        loop.handleMessage(connection, Message.ready());
        return connection;
    }

    @Test
    void 방장이_아닌_START는_NOT_LEADER로_요청자에게만_거절한다() {
        FakeConnection a = ready("태식", Character.USAGI);
        FakeConnection b = ready("지용", Character.CHIIKAWA);
        a.clear();
        b.clear();

        loop.handleMessage(b, Message.start());

        assertReject(b, MessageType.START, RejectCode.NOT_LEADER);
        assertEquals(1, b.sent.size());
        assertTrue(a.sent.isEmpty());
    }

    @Test
    void 준비_안_된_사람이_있으면_NOT_ALL_READY_후_시작하지_않는다() {
        FakeConnection a = ready("태식", Character.USAGI);
        FakeConnection b = joined("지용");
        loop.handleMessage(b, Message.select(Character.CHIIKAWA));
        a.clear();
        b.clear();

        loop.handleMessage(a, Message.start());

        assertReject(a, MessageType.START, RejectCode.NOT_ALL_READY);
        assertTrue(b.sent.isEmpty());
        loop.handleMessage(b, Message.ready());
        loop.handleMessage(a, Message.start());
        assertTrue(a.types().contains(MessageType.GAME_START));
    }

    @Test
    void 중복_START는_GAME_IN_PROGRESS로_거절하고_판을_다시_만들지_않는다() {
        FakeConnection a = ready("태식", Character.USAGI);
        loop.handleMessage(a, Message.start());
        a.clear();

        loop.handleMessage(a, Message.start());

        assertEquals(List.of(MessageType.REJECT), a.types());
        assertReject(a, MessageType.START, RejectCode.GAME_IN_PROGRESS);
    }

    @Test
    void 한_명_두_명_세_명_모두_방장_START로만_시작한다() {
        Character[] characters = Character.values();
        for (int count = 1; count <= 3; count++) {
            loop = new GameLoop(logs::add);
            List<FakeConnection> peers = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                peers.add(ready("p" + i, characters[i]));
            }
            for (FakeConnection peer : peers) {
                assertFalse(peer.types().contains(MessageType.GAME_START), count + "명: 준비만으로 시작했다");
            }
            for (int i = 1; i < count; i++) {
                loop.handleMessage(peers.get(i), Message.start());
                assertReject(peers.get(i), MessageType.START, RejectCode.NOT_LEADER);
            }
            loop.handleMessage(peers.getFirst(), Message.start());
            for (FakeConnection peer : peers) {
                assertTrue(peer.types().contains(MessageType.GAME_START), count + "명: 시작하지 않았다");
                assertTrue(peer.types().contains(MessageType.RUN_MAP), count + "명: 판이 열리지 않았다");
            }
        }
    }

    @Test
    void 방장이_나가면_다음_사람이_방장이_되어_시작한다() {
        FakeConnection a = ready("하나", Character.USAGI);
        FakeConnection b = ready("둘", Character.CHIIKAWA);
        FakeConnection c = ready("셋", Character.HACHIWARE);
        logs.clear();

        loop.handleMessage(a, Message.leave());

        assertEquals("둘", b.last().fields().get(Message.LEADER));
        assertEquals("둘", c.last().fields().get(Message.LEADER));
        assertEquals(List.of("[퇴장] 하나 (2/3)", "[방장 변경] 둘"), logs);
        loop.handleMessage(c, Message.start());
        assertReject(c, MessageType.START, RejectCode.NOT_LEADER);
        loop.handleMessage(b, Message.start());
        assertTrue(c.types().contains(MessageType.GAME_START));
    }
}
