package chiikawa.server;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import chiikawa.common.model.Character;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GameLoopChatTest {
    private final AtomicLong clock = new AtomicLong();
    private final GameLoop loop = new GameLoop(s -> {}, FakeTurnTimer::new, new Random(1), clock::get);
    private GameLoopTest.FakeConnection join(String name) {
        var c = new GameLoopTest.FakeConnection();
        loop.handleMessage(c, Message.hello(name));
        return c;
    }
    private static void rejected(GameLoopTest.FakeConnection c, RejectCode code) {
        assertEquals(Message.reject(MessageType.CHAT, code), c.last());
        assertFalse(c.closed);
    }

    @ParameterizedTest @ValueSource(ints = {1, 2, 3})
    void allParticipantsReceiveServerNameWithoutGameStateChanges(int count) {
        var peers = new ArrayList<GameLoopTest.FakeConnection>();
        for (int i = 0; i < count; i++) peers.add(join("p" + i));
        peers.forEach(GameLoopTest.FakeConnection::clear);
        loop.handleMessage(peers.getFirst(), new Message(MessageType.CHAT,
                Map.of(Message.TEXT, "  안녕  ", Message.NICKNAME, "가짜")));
        for (var c : peers) assertEquals(List.of(Message.chatMessage("p0", "안녕")), c.sent);
    }

    @Test void validationAndRecoveryKeepConnection() {
        var c = new GameLoopTest.FakeConnection();
        loop.handleMessage(c, Message.chat("안녕")); rejected(c, RejectCode.NOT_JOINED);
        loop.handleMessage(c, Message.hello("ts"));
        loop.handleMessage(c, new Message(MessageType.CHAT)); rejected(c, RejectCode.BAD_FORMAT);
        for (String text : List.of("a|b", "a\nb", "a\tb")) {
            loop.handleMessage(c, Message.chat(text)); rejected(c, RejectCode.BAD_FORMAT);
        }
        loop.handleMessage(c, Message.chat("　 ")); rejected(c, RejectCode.CHAT_EMPTY);
        loop.handleMessage(c, Message.chat("가".repeat(201))); rejected(c, RejectCode.CHAT_TOO_LONG);
        loop.handleMessage(c, Message.chat("정상"));
        assertEquals(Message.chatMessage("ts", "정상"), c.last());
    }

    @Test void exactRateBoundaryFailedRequestsAndIndependentConnections() {
        var a = join("ts"); var b = join("jy");
        loop.handleMessage(a, Message.chat("첫글"));
        clock.set(999_999_999L);
        loop.handleMessage(a, Message.chat("빠름")); rejected(a, RejectCode.CHAT_TOO_FAST);
        loop.handleMessage(b, Message.chat("다른연결"));
        assertEquals(Message.chatMessage("jy", "다른연결"), a.last());
        clock.set(1_000_000_000L);
        loop.handleMessage(a, Message.chat("경계"));
        assertEquals(Message.chatMessage("ts", "경계"), b.last());
        loop.handleDisconnect(a);
        loop.handleMessage(a, Message.hello("ts"));
        loop.handleMessage(a, Message.chat("다시입장"));
        assertEquals(Message.chatMessage("ts", "다시입장"), b.last());
    }

    @Test void canChatDuringVoteAndAnotherPlayersTurnWithoutAdvancingState() {
        var a = join("ts"); var b = join("jy");
        loop.handleMessage(a, Message.select(Character.USAGI));
        loop.handleMessage(b, Message.select(Character.CHIIKAWA));
        loop.handleMessage(a, Message.ready()); loop.handleMessage(b, Message.ready());
        loop.handleMessage(a, Message.start());
        a.clear(); b.clear();
        loop.handleMessage(b, Message.chat("투표중"));
        assertEquals(List.of(Message.chatMessage("jy", "투표중")), a.sent);
        loop.handleMessage(a, Message.vote("1-1")); loop.handleMessage(b, Message.vote("1-1"));
        a.clear(); b.clear(); clock.addAndGet(1_000_000_000L);
        loop.handleMessage(b, Message.chat("내차례아님"));
        assertEquals(List.of(Message.chatMessage("jy", "내차례아님")), a.sent);
    }

    @Test void newJoinGetsNoHistoryAndDepartedPeerGetsNoMessages() {
        var a = join("a");
        loop.handleMessage(a, Message.chat("지난글"));
        var b = join("b");
        assertFalse(b.types().contains(MessageType.CHAT_MESSAGE));
        loop.handleDisconnect(a); a.clear(); b.clear();
        loop.handleMessage(b, Message.chat("지금글"));
        assertTrue(a.sent.isEmpty());
        assertEquals(List.of(Message.chatMessage("b", "지금글")), b.sent);
    }

    @Test void chatWorksAtResultAndRematchLobbyWithoutResettingRateLimit() {
        var game = new GameLoopRematchTest(); game.start(2); game.finish();
        var a = game.peers.getFirst(); var b = game.peers.getLast();
        game.loop.handleMessage(a, Message.chat("다시하자"));
        assertEquals(Message.chatMessage("p0", "다시하자"), b.last());
        game.loop.handleMessage(a, Message.rematch()); game.loop.handleMessage(b, Message.rematch());
        assertEquals("WAITING", game.last(a, MessageType.ROOM_STATE).fields().get(Message.PHASE));
        game.loop.handleMessage(a, Message.chat("연속")); rejected(a, RejectCode.CHAT_TOO_FAST);
        game.loop.handleMessage(b, Message.chat("준비할게"));
        assertEquals(Message.chatMessage("p1", "준비할게"), a.last());
    }

    @Test @Timeout(10) void concurrentQueueDeliveryHasIdenticalOrderAndNoDuplicates() throws Exception {
        var peers = List.of(join("a"), join("b"), join("c"));
        peers.forEach(c -> { c.clear(); c.latch = new CountDownLatch(3); });
        var gate = new CountDownLatch(1);
        loop.start();
        try (var executor = Executors.newFixedThreadPool(3)) {
            for (int i = 0; i < 3; i++) {
                int index = i;
                executor.submit(() -> { gate.await(); loop.submitMessage(peers.get(index), Message.chat("글" + index)); return null; });
            }
            gate.countDown();
            for (var c : peers) assertTrue(c.latch.await(2, TimeUnit.SECONDS));
        } finally { loop.stop(); }
        assertEquals(3, new HashSet<>(peers.getFirst().sent).size());
        for (var c : peers) assertEquals(peers.getFirst().sent, c.sent);
    }
}
