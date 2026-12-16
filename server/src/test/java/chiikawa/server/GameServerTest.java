package chiikawa.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 실제 소켓으로 서버의 기본 동작(세션, 메시지 변환 연결, 연결 닫기)을 확인한다.
 * 방 규칙 시나리오 전체는 jy의 GameServerIntegrationTest(T028·T035·T040)에서 확인한다.
 */
@Timeout(10)
class GameServerTest {

    /** 줄 단위로 읽고 쓰는 시험용 클라이언트. */
    static final class RawClient implements AutoCloseable {
        final Socket socket;
        final BufferedReader reader;
        final OutputStream out;

        RawClient(int port) throws IOException {
            socket = new Socket("localhost", port);
            socket.setSoTimeout(2000);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = socket.getOutputStream();
        }

        void send(String line) throws IOException {
            out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
        }

        String read() throws IOException {
            return reader.readLine();
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }

    private GameServer server;
    private final List<RawClient> clients = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException {
        server = new GameServer(0, line -> { }); // 시험 출력이 로그로 지저분해지지 않게 버린다
        server.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        for (RawClient client : clients) {
            client.close();
        }
        server.stop();
    }

    private RawClient connect() throws IOException {
        RawClient client = new RawClient(server.getPort());
        clients.add(client);
        return client;
    }

    @Test
    void longUnknownCommandKeepsConnection() throws Exception {
        RawClient client = connect();
        client.send("A".repeat(1000));
        assertTrue(client.read().startsWith("REJECT "));
        client.send("HELLO version=10|nickname=ts");
        assertEquals("WELCOME nickname=ts", client.read());
    }

    @Test
    void previousVersionIsRejectedBeforeJoining() throws Exception {
        RawClient client = connect();
        client.send("HELLO version=7|nickname=ts");
        assertTrue(client.read().contains("code=VERSION_MISMATCH"));
    }

    private RawClient joined(String nickname) throws IOException {
        RawClient client = connect();
        client.send("HELLO version=10|nickname=" + nickname);
        assertEquals("WELCOME nickname=" + nickname, client.read());
        assertTrue(client.read().startsWith("ROOM_STATE "));
        return client;
    }

    @Test
    void 빈_포트로_시작하면_실제_포트를_알려준다() {
        assertTrue(server.getPort() > 0);
    }

    @Test
    void 입장하면_WELCOME과_ROOM_STATE를_받는다() throws IOException {
        RawClient a = connect();
        a.send("HELLO version=10|nickname=태식");

        assertEquals("WELCOME nickname=태식", a.read());
        assertEquals("ROOM_STATE phase=WAITING|players=태식:-:WAIT|leader=태식", a.read());
    }

    @Test
    void 다른_사람의_입장과_선택이_모두에게_보인다() throws IOException {
        RawClient a = joined("태식");
        RawClient b = joined("지용");
        assertEquals("ROOM_STATE phase=WAITING|players=태식:-:WAIT,지용:-:WAIT|leader=태식", a.read());

        b.send("SELECT character=usagi");

        String expected = "ROOM_STATE phase=WAITING|players=태식:-:WAIT,지용:USAGI:WAIT|leader=태식";
        assertEquals(expected, a.read());
        assertEquals(expected, b.read());
    }

    @Test
    void 형식이_틀린_줄은_BAD_FORMAT이고_연결은_유지된다() throws IOException {
        RawClient a = connect();
        a.send("hello version=1");
        assertEquals("REJECT request=UNKNOWN|code=BAD_FORMAT|message=메시지 형식이 올바르지 않습니다", a.read());

        a.send("HELLO version=10|nickname=태식");
        assertEquals("WELCOME nickname=태식", a.read());
    }

    @Test
    void 읽을_수_있는_종류의_형식_오류는_그_종류로_알려준다() throws IOException {
        RawClient a = connect();
        a.send("HELLO version=1|");
        assertEquals("REJECT request=HELLO|code=BAD_FORMAT|message=메시지 형식이 올바르지 않습니다", a.read());
    }

    @Test
    void 모르는_종류는_UNKNOWN_COMMAND() throws IOException {
        RawClient a = connect();
        a.send("FUTURE");
        assertEquals("REJECT request=FUTURE|code=UNKNOWN_COMMAND|message=알 수 없는 요청입니다", a.read());
    }

    @Test
    void 너무_긴_줄은_버리고_BAD_FORMAT_후_다음_줄을_처리한다() throws IOException {
        RawClient a = connect();
        a.send("HELLO version=10|nickname=" + "가".repeat(2000));
        assertEquals("REJECT request=UNKNOWN|code=BAD_FORMAT|message=메시지 형식이 올바르지 않습니다", a.read());

        a.send("HELLO version=10|nickname=태식");
        assertEquals("WELCOME nickname=태식", a.read());
    }

    @Test
    void 가득_찬_방이면_ROOM_FULL을_받은_뒤_서버가_연결을_닫는다() throws IOException {
        joined("하나");
        joined("둘");
        joined("셋");

        RawClient fourth = connect();
        fourth.send("HELLO version=10|nickname=넷");

        assertEquals("REJECT request=HELLO|code=ROOM_FULL|message=방이 가득 찼습니다", fourth.read());
        assertNull(fourth.read());
    }

    @Test
    void LEAVE하면_서버가_연결을_닫고_남은_사람에게_알린다() throws IOException {
        RawClient a = joined("태식");
        RawClient b = joined("지용");
        a.read(); // 지용 입장 알림

        b.send("LEAVE");

        assertNull(b.read());
        assertEquals("ROOM_STATE phase=WAITING|players=태식:-:WAIT|leader=태식", a.read());
    }

    @Test
    void 연결이_강제로_끊기면_방에서_빠진다() throws IOException {
        RawClient a = joined("태식");
        RawClient b = joined("지용");
        a.read(); // 지용 입장 알림

        b.close();

        assertEquals("ROOM_STATE phase=WAITING|players=태식:-:WAIT|leader=태식", a.read());
    }

    @Test
    void 서버를_멈추면_클라이언트_연결이_닫힌다() throws Exception {
        RawClient a = joined("태식");

        server.stop();

        try {
            assertNull(a.read());
        } catch (SocketTimeoutException e) {
            throw new AssertionError("서버가 연결을 닫지 않았습니다", e);
        } catch (IOException e) {
            // 연결 재설정(RST)도 닫힌 것으로 본다
        }
    }
}
