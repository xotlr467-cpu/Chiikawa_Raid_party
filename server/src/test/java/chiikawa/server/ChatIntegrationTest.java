package chiikawa.server;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(10)
class ChatIntegrationTest {
    private GameServer server;
    private final List<Peer> peers = new ArrayList<>();
    private final MessageCodec codec = new MessageCodec();
    private static class Peer implements AutoCloseable {
        final Socket socket;
        final BufferedReader reader;
        Peer(int port) throws Exception {
            socket = new Socket("localhost", port); socket.setSoTimeout(2000);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        }
        void send(String text) throws Exception {
            socket.getOutputStream().write((text + "\n").getBytes(StandardCharsets.UTF_8));
            socket.getOutputStream().flush();
        }
        String read() throws Exception { return reader.readLine(); }
        public void close() throws Exception { socket.close(); }
    }
    @BeforeEach void start() throws Exception { server = new GameServer(0, s -> {}); server.start(); }
    @AfterEach void stop() throws Exception { for (var p : peers) p.close(); server.stop(); }
    private Peer connect() throws Exception {
        var peer = new Peer(server.getPort()); peers.add(peer); return peer;
    }
    private Peer join(String name) throws Exception {
        var p = connect(); p.send(codec.encode(Message.hello(name)));
        assertEquals("WELCOME nickname=" + name, p.read());
        for (var peer : peers) assertTrue(peer.read().startsWith("ROOM_STATE "));
        return p;
    }
    private void reject(Peer p, String line, String request, RejectCode code) throws Exception {
        p.send(line); assertEquals(codec.encode(Message.reject(request, code)), p.read());
    }

    @ParameterizedTest @ValueSource(ints = {1, 2, 3})
    void tcpBroadcastUnicodeAndServerOwnedName(int count) throws Exception {
        for (int i = 0; i < count; i++) join("p" + i);
        peers.getFirst().send("CHAT text=  😀 회복 = 필요해  |nickname=가짜");
        for (var p : peers) assertEquals(codec.encode(Message.chatMessage("p0", "😀 회복 = 필요해")), p.read());
    }

    @Test void malformedOversizedAndSemanticRejectsKeepSocketUsable() throws Exception {
        var p = connect();
        reject(p, "CHAT text=안녕", "CHAT", RejectCode.NOT_JOINED);
        p.send(codec.encode(Message.hello("ts"))); p.read(); p.read();
        reject(p, "CHAT", "CHAT", RejectCode.BAD_FORMAT);
        reject(p, "CHAT text=", "CHAT", RejectCode.CHAT_EMPTY);
        reject(p, "CHAT text=" + "가".repeat(201), "CHAT", RejectCode.CHAT_TOO_LONG);
        reject(p, "CHAT text=a|b", "CHAT", RejectCode.BAD_FORMAT);
        reject(p, "CHAT text=a\tb", "CHAT", RejectCode.BAD_FORMAT);
        reject(p, "CHAT text=" + "a".repeat(1100), "UNKNOWN", RejectCode.BAD_FORMAT);
        p.send("CHAT text=정상"); assertEquals(codec.encode(Message.chatMessage("ts", "정상")), p.read());
        reject(p, "CHAT text=연속", "CHAT", RejectCode.CHAT_TOO_FAST);
        p.send("SELECT character=USAGI"); assertTrue(p.read().startsWith("ROOM_STATE "));
    }
}
