package chiikawa.server;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.*;

@Timeout(10)
class HeartbeatIntegrationTest {
    private GameServer server;
    private final MessageCodec codec = new MessageCodec();
    private final List<String> logs = new CopyOnWriteArrayList<>();
    static class Peer implements AutoCloseable {
        final Socket socket; final BufferedReader reader;
        Peer(int port) throws Exception {
            socket = new Socket("localhost", port); socket.setSoTimeout(3000);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        }
        void send(String line) throws Exception { raw(line + "\n"); }
        void raw(String text) throws Exception { socket.getOutputStream().write(text.getBytes(StandardCharsets.UTF_8)); socket.getOutputStream().flush(); }
        String read() throws Exception { return reader.readLine(); }
        String until(String prefix) throws Exception {
            String line;
            while ((line = read()) != null) if (line.startsWith(prefix)) return line;
            fail("연결 종료: " + prefix); return null;
        }
        public void close() throws Exception { socket.close(); }
    }
    @BeforeEach void start() throws Exception {
        server = new GameServer(0, logs::add, new HeartbeatSettings(100, 1200)); server.start();
    }
    @AfterEach void stop() throws Exception { server.stop(); }
    private void join(Peer p, String name) throws Exception {
        p.send(codec.encode(Message.hello(name))); p.until("WELCOME"); p.until("ROOM_STATE");
    }
    @Test void pingBeforeWelcomePreservesValueAndRejectsInvalidFormatAndOldVersion() throws Exception {
        try (var p = new Peer(server.getPort())) {
            p.send("PING token=00042"); assertEquals("PONG token=00042", p.read());
            p.send("PING token=-1"); assertEquals(codec.encode(Message.reject("PING", RejectCode.BAD_FORMAT)), p.read());
            p.send("PING token=" + "a".repeat(1100));
            assertEquals(codec.encode(Message.reject("UNKNOWN", RejectCode.BAD_FORMAT)), p.read());
            p.send("PONG token=42");
            assertEquals(codec.encode(Message.reject("PONG", RejectCode.UNKNOWN_COMMAND)), p.read());
            p.send("HELLO version=3|nickname=old");
            assertEquals(codec.encode(Message.reject("HELLO", RejectCode.VERSION_MISMATCH)), p.read());
            assertNull(p.read());
        }
    }
    @Test void silentLobbyPeerIsRemovedAndPartialLineCannotKeepItAlive() throws Exception {
        try (var quiet = new Peer(server.getPort()); var observer = new Peer(server.getPort())) {
            join(quiet, "quiet"); join(observer, "observer");
            quiet.raw("PING token=1");
            String line;
            do { Thread.sleep(20); observer.send("PING token=9"); line = observer.read(); }
            while (!line.startsWith("ROOM_STATE phase=WAITING|players=observer:"));
            while (quiet.read() != null) { /* 입장 뒤 남은 상태를 읽어 EOF를 확인한다. */ }
        }
    }
    @Test void silentBattlePeerProducesLeftOverRealTcp() throws Exception {
        try (var quiet = new Peer(server.getPort()); var observer = new Peer(server.getPort())) {
            join(quiet, "quiet"); join(observer, "observer");
            quiet.send("SELECT character=USAGI"); quiet.send("READY");
            observer.send("SELECT character=CHIIKAWA"); observer.send("READY");
            // 012: 먼저 들어온 quiet가 방장이다. 둘 다 준비한 상태를 본 뒤 시작한다.
            observer.until("ROOM_STATE phase=WAITING|players=quiet:USAGI:READY,observer:CHIIKAWA:READY");
            quiet.send("START");
            observer.until("RUN_STATE phase=VOTE");
            quiet.send("VOTE node=1-1"); observer.send("VOTE node=1-1");
            observer.until("RUN_STATE phase=BATTLE");
            String line;
            do { Thread.sleep(20); observer.send("PING token=9"); line = observer.read(); }
            while (!(line.startsWith("BATTLE_LOG") && line.contains("action=LEFT")));
            assertTrue(line.contains("actor=quiet"));
        }
    }
    @Test void anyCompleteMessageRestartsServerDeadline() throws Exception {
        try (var p = new Peer(server.getPort())) {
            for (int i = 0; i < 5; i++) {
                Thread.sleep(350); p.send("FUTURE");
                assertTrue(p.read().contains("UNKNOWN_COMMAND"));
            }
            p.send("PING token=7"); assertEquals("PONG token=7", p.read());
        }
    }
    @Test void pingDoesNotConsumeChatQuotaOrProduceGameMessages() throws Exception {
        try (var p = new Peer(server.getPort())) {
            join(p, "ts"); var before = List.copyOf(logs);
            p.send("PING token=1"); assertEquals("PONG token=1", p.read());
            assertEquals(before, logs, "정상 연결 확인은 서버 기록에 남지 않는다");
            p.send("CHAT text=first"); assertEquals("CHAT_MESSAGE nickname=ts|text=first", p.read());
            p.send("PING token=2"); assertEquals("PONG token=2", p.read());
            p.send("CHAT text=second"); assertTrue(p.read().contains("CHAT_TOO_FAST"));
        }
    }
}
