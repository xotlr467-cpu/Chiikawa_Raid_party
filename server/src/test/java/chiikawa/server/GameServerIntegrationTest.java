package chiikawa.server;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.RepeatedTest;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.model.Character;
import static org.junit.jupiter.api.Assertions.*;

/** 통신 규약의 입장 시나리오를 실제 서버와 소켓으로 검증한다(T028). */
@Timeout(10)
class GameServerIntegrationTest {
    private GameServer server;
    private final List<Peer> peers = new ArrayList<>();

    private static final class Peer implements AutoCloseable {
        final Socket socket;
        final BufferedReader reader;
        Peer(int port) throws Exception {
            socket = new Socket("localhost", port);
            socket.setSoTimeout(2000);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        }
        void send(String line) throws Exception {
            socket.getOutputStream().write((line + "\n").getBytes(StandardCharsets.UTF_8));
            socket.getOutputStream().flush();
        }
        String read() throws Exception { return reader.readLine(); }
        @Override public void close() throws Exception { socket.close(); }
    }

    @BeforeEach void start() throws Exception {
        server = new GameServer(0, line -> {});
        server.start();
    }
    @AfterEach void stop() throws Exception {
        for (Peer peer : peers) { peer.close(); }
        server.stop();
    }
    private Peer connect() throws Exception {
        Peer peer = new Peer(server.getPort());
        peers.add(peer);
        return peer;
    }
    private Peer join(String nickname) throws Exception {
        Peer peer = connect();
        peer.send("HELLO version=1|nickname=" + nickname);
        assertEquals("WELCOME nickname=" + nickname, peer.read());
        return peer;
    }

    @Test void threeClientsSeeIdenticalRosterAndFourthIsRejectedThenDisconnectUpdatesBoth() throws Exception {
        Peer a = join("ts");
        assertEquals("ROOM_STATE phase=WAITING|players=ts:-:WAIT", a.read());
        Peer b = join("jy");
        String two = "ROOM_STATE phase=WAITING|players=ts:-:WAIT,jy:-:WAIT";
        assertEquals(two, a.read());
        assertEquals(two, b.read());
        Peer c = join("guest");
        String three = two + ",guest:-:WAIT";
        for (Peer peer : List.of(a, b, c)) { assertEquals(three, peer.read()); }
        Peer fourth = joinRejected("extra", "ROOM_FULL", "방이 가득 찼습니다");
        assertNull(fourth.read());
        c.close();
        assertEquals(two, a.read());
        assertEquals(two, b.read());
    }

    private Peer joinRejected(String nickname, String code, String message) throws Exception {
        Peer peer = connect();
        peer.send("HELLO version=1|nickname=" + nickname);
        assertEquals("REJECT request=HELLO|code=" + code + "|message=" + message, peer.read());
        return peer;
    }

    @Test void malformedRequestDoesNotChangeOtherClientsAndSenderCanContinue() throws Exception {
        Peer a = join("ts"); a.read();
        Peer b = join("jy"); b.read(); a.read();
        b.send("HELLO version=1|");
        assertEquals("REJECT request=HELLO|code=BAD_FORMAT|message=메시지 형식이 올바르지 않습니다", b.read());
        b.send("LEAVE");
        // 다음 알림이 퇴장 상태인지 확인해 다른 사람에게 불필요한 알림이 없었는지도 검사한다.
        assertEquals("ROOM_STATE phase=WAITING|players=ts:-:WAIT", a.read());
        assertNull(b.read());
    }

    @Test void duplicateNicknameCanRetryOnSameConnection() throws Exception {
        Peer a = join("ts"); a.read();
        Peer b = joinRejected("ts", "NICKNAME_TAKEN", "이미 사용 중인 닉네임입니다");
        b.send("HELLO version=1|nickname=jy");
        assertEquals("WELCOME nickname=jy", b.read());
        String state = "ROOM_STATE phase=WAITING|players=ts:-:WAIT,jy:-:WAIT";
        assertEquals(state, a.read());
        assertEquals(state, b.read());
    }

    @RepeatedTest(20)
    void concurrentSelectionHasExactlyOneWinnerAndIdenticalSnapshots() throws Exception {
        Peer a = join("ts"); a.read();
        Peer b = join("jy"); b.read(); a.read();
        Peer c = join("guest"); c.read(); a.read(); b.read();
        List<Peer> contenders = List.of(a, b, c);
        CountDownLatch ready = new CountDownLatch(3);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(3)) {
            var sends = contenders.stream().map(peer -> executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(2, TimeUnit.SECONDS));
                peer.send("SELECT character=USAGI");
                return null;
            })).toList();
            try {
                assertTrue(ready.await(2, TimeUnit.SECONDS));
            } finally {
                start.countDown();
            }
            for (var send : sends) { send.get(2, TimeUnit.SECONDS); }
        }
        MessageCodec codec = new MessageCodec();
        List<String> snapshots = new ArrayList<>();
        int rejected = 0;
        String winner = null;
        for (int i = 0; i < contenders.size(); i++) {
            Peer peer = contenders.get(i);
            Message first = codec.decode(peer.read());
            Message snapshot;
            if (first.type() == chiikawa.common.protocol.MessageType.REJECT) {
                rejected++;
                assertEquals("CHARACTER_TAKEN", first.field(Message.CODE).orElseThrow());
                snapshot = codec.decode(peer.read());
            } else {
                snapshot = first;
                List<PlayerEntry> entries = PlayerEntry.decodeList(snapshot.field(Message.PLAYERS).orElseThrow());
                if (entries.get(i).character() == Character.USAGI) { winner = entries.get(i).nickname(); }
                else {
                    Message rejection = codec.decode(peer.read());
                    assertEquals(chiikawa.common.protocol.MessageType.REJECT, rejection.type());
                    assertEquals("CHARACTER_TAKEN", rejection.field(Message.CODE).orElseThrow());
                    rejected++;
                }
            }
            assertEquals(chiikawa.common.protocol.MessageType.ROOM_STATE, snapshot.type());
            List<PlayerEntry> entries = PlayerEntry.decodeList(snapshot.field(Message.PLAYERS).orElseThrow());
            assertEquals(1, entries.stream().filter(player -> player.character() == Character.USAGI).count());
            snapshots.add(codec.encode(snapshot));
        }
        assertEquals(2, rejected);
        assertNotNull(winner);
        assertEquals(snapshots.get(0), snapshots.get(1));
        assertEquals(snapshots.get(0), snapshots.get(2));
    }
}
