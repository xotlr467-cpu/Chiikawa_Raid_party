package chiikawa.server;

import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RejectCode;
import chiikawa.server.GameLoopTest.FakeConnection;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class ResumeTest {
    private long now;
    private final List<String> logs = new ArrayList<>();
    private final GameLoop loop = new GameLoop(logs::add, FakeTurnTimer::new, new Random(1), () -> now);

    private FakeConnection open(Message hello) {
        var player = new FakeConnection();
        loop.handleMessage(player, hello);
        return player;
    }

    private FakeConnection ready(String name, Character role) {
        var player = open(Message.helloWithResume(name));
        loop.handleMessage(player, Message.select(role));
        loop.handleMessage(player, Message.ready());
        return player;
    }

    private static String token(FakeConnection player) {
        return player.sent.getFirst().field(Message.SESSION).orElseThrow();
    }

    private void rejected(String name, String token) {
        var peer = open(Message.resumeHello(name, token));
        assertEquals(List.of(Message.reject(MessageType.HELLO, RejectCode.RESUME_INVALID)), peer.sent);
        assertTrue(peer.closed);
    }

    @Test
    void verifiesOwnerAndRetainsPendingVoteWithoutBroadcastingPrivateMessages() {
        var a = ready("가", Character.USAGI);
        var b = ready("나", Character.CHIIKAWA);
        loop.handleMessage(a, Message.start());
        loop.handleMessage(a, Message.vote("1-1"));
        String secret = token(a);
        assertNotEquals(secret, token(b));
        assertFalse(a.sent.getFirst().toString().contains(secret));
        var active = open(Message.resumeHello("가", secret));
        assertEquals(Message.reject(MessageType.HELLO, RejectCode.RESUME_BUSY), active.last());
        assertTrue(active.closed);
        loop.handleDisconnect(a);
        rejected("가", token(b));
        rejected("나", secret);
        assertEquals(MessageType.REJECT, open(Message.hello("가")).last().type());
        var stale = open(Message.resumeHello("가", secret).withField(Message.VERSION, "-1"));
        assertEquals(Message.reject(MessageType.HELLO, RejectCode.VERSION_MISMATCH), stale.last());
        b.clear();
        now = TimeUnit.SECONDS.toNanos(59);
        var restored = open(Message.resumeHello("가", secret));
        assertEquals(secret, token(restored));
        assertEquals(List.of(MessageType.WELCOME, MessageType.ROOM_STATE, MessageType.GAME_START, MessageType.RUN_MAP,
                MessageType.RUN_STATE, MessageType.DECK), restored.types());
        assertEquals("가:1-1", restored.sent.get(4).field(Message.VOTES).orElseThrow());
        assertTrue(b.sent.isEmpty());
        loop.handleDisconnect(a);
        now = TimeUnit.SECONDS.toNanos(61);
        loop.expireReservations();
        loop.handleMessage(b, Message.vote("1-1"));
        assertTrue(restored.types().contains(MessageType.HAND));
        assertFalse(b.types().contains(MessageType.HAND));
        assertTrue(logs.stream().noneMatch(line -> line.contains(secret)));
    }

    @Test
    void expiryReleasesSeatAndExplicitLeaveNeverReservesIt() {
        var a = ready("가", Character.USAGI);
        var b = ready("나", Character.CHIIKAWA);
        loop.handleMessage(a, Message.start());
        loop.handleDisconnect(a);
        now = TimeUnit.SECONDS.toNanos(Protocol.RESUME_SECONDS);
        loop.expireReservations();
        rejected("가", token(a));
        var room = b.sent.stream().filter(m -> m.type() == MessageType.ROOM_STATE).toList().getLast();
        assertEquals("나", room.field(Message.LEADER).orElseThrow());
        loop.handleMessage(b, Message.leave());
        loop.handleDisconnect(b);
        rejected("나", token(b));
        assertEquals(MessageType.WELCOME, open(Message.hello("가")).sent.getFirst().type());
    }

    private static final MessageCodec CODEC = new MessageCodec();

    private static void send(Socket socket, Message... requests) throws Exception {
        for (var request : requests) {
            socket.getOutputStream().write((CODEC.encode(request) + "\n").getBytes(StandardCharsets.UTF_8));
        }
    }

    private static BufferedReader reader(Socket socket) throws Exception {
        socket.setSoTimeout(3000);
        return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
    }

    private static Message until(BufferedReader reader, MessageType type) throws Exception {
        while (true) {
            Message message = CODEC.decode(reader.readLine());
            assertNotEquals(MessageType.REJECT, message.type());
            if (message.type() == type) return message;
        }
    }

    @Test @Timeout(10)
    void realSocketLossRestoresBattleAndSameHandAndCanContinue() throws Exception {
        var reserved = new CountDownLatch(1);
        var server = new GameServer(0, line -> {
            if (line.startsWith("[재접속 대기]")) reserved.countDown();
        });
        server.start();
        try {
            Message welcome;
            Message hand;
            Message battle;
            try (var first = new Socket("localhost", server.getPort())) {
                var reader = reader(first);
                send(first, Message.helloWithResume("토끼"), Message.select(Character.USAGI),
                        Message.ready(), Message.start(), Message.vote("1-1"));
                welcome = until(reader, MessageType.WELCOME);
                hand = until(reader, MessageType.HAND);
                battle = until(reader, MessageType.BATTLE_STATE);
            }
            assertTrue(reserved.await(3, TimeUnit.SECONDS));
            try (var next = new Socket("localhost", server.getPort())) {
                var reader = reader(next);
                send(next, Message.resumeHello("토끼", welcome.field(Message.SESSION).orElseThrow()));
                assertEquals(welcome, until(reader, MessageType.WELCOME));
                assertEquals(hand, until(reader, MessageType.HAND));
                var snapshot = until(reader, MessageType.BATTLE_STATE);
                assertEquals(battle, snapshot.withField(Message.TIME_LEFT_MS, battle.field(Message.TIME_LEFT_MS).orElseThrow()));
                until(reader, MessageType.DECK);
                send(next, Message.endTurn());
                assertNotEquals(battle.field(Message.ROUND), until(reader, MessageType.BATTLE_STATE).field(Message.ROUND));
            }
        } finally {
            server.stop();
        }
    }
}
