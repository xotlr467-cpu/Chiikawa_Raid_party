package chiikawa.client;

import chiikawa.client.console.ConsoleClient;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class ConsoleClientTest {
    private interface Script { void run(BufferedReader reader, PrintWriter writer) throws Exception; }

    private String run(String input, Script script) throws Exception {
        try (ServerSocket server = new ServerSocket(0);
             var executor = Executors.newSingleThreadExecutor()) {
            server.setSoTimeout(2000);
            var peer = executor.submit(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(2000);
                    script.run(new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)),
                            new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8));
                }
                return null;
            });
            StringWriter output = new StringWriter();
            new ConsoleClient(new StringReader(input), new PrintWriter(output, true)).run("localhost", server.getLocalPort());
            peer.get(2, TimeUnit.SECONDS);
            return output.toString();
        }
    }

    @Test void validatesNicknameLocallyDisplaysRosterAndLeavesWithoutDisconnectWarning() throws Exception {
        String output = run("\na|b\n  지용  \nhelp\nleave\n", (reader, writer) -> {
            assertEquals("HELLO version=1|nickname=지용", reader.readLine());
            writer.println("WELCOME nickname=지용");
            writer.println("ROOM_STATE phase=WAITING|players=태식:USAGI:READY,지용:-:WAIT");
            assertEquals("LEAVE", reader.readLine());
        });
        assertTrue(output.contains("닉네임은 1~12자"));
        assertTrue(output.contains("입장 완료: 지용"));
        assertTrue(output.contains("P1 태식 [우사기] 준비완료"));
        assertTrue(output.contains("P2 지용 [미선택] 준비안됨"));
        assertTrue(output.contains("help"));
        assertFalse(output.contains("서버와 연결이 끊겼습니다"));
    }

    @Test void rejectedNicknamePromptsAgainOnSameConnection() throws Exception {
        String output = run("ts\njy\nleave\n", (reader, writer) -> {
            assertEquals("HELLO version=1|nickname=ts", reader.readLine());
            writer.println("REJECT request=HELLO|code=NICKNAME_TAKEN|message=다른 닉네임을 골라주세요");
            assertEquals("HELLO version=1|nickname=jy", reader.readLine());
            writer.println("WELCOME nickname=jy");
            writer.println("ROOM_STATE phase=WAITING|players=jy:-:WAIT");
            assertEquals("LEAVE", reader.readLine());
        });
        assertTrue(output.contains("다른 닉네임을 골라주세요"));
        assertTrue(output.contains("입장 완료: jy"));
    }

    @Test void fullRoomShowsServerReasonAndExitsWithoutSendingMoreInput() throws Exception {
        String output = run("jy\nleave\n", (reader, writer) -> {
            assertEquals("HELLO version=1|nickname=jy", reader.readLine());
            writer.println("REJECT request=HELLO|code=ROOM_FULL|message=방이 가득 찼습니다");
            assertNull(reader.readLine());
        });
        assertTrue(output.contains("방이 가득 찼습니다"));
        assertFalse(output.contains("서버와 연결이 끊겼습니다"));
    }

    @Test void remoteDisconnectExitsEvenWhenKeyboardIsStillWaiting() throws Exception {
        try (var input = new java.io.PipedReader(); var keyboard = new java.io.PipedWriter(input);
             ServerSocket server = new ServerSocket(0); var executor = Executors.newSingleThreadExecutor()) {
            StringWriter output = new StringWriter();
            var client = executor.submit(() -> {
                new ConsoleClient(input, new PrintWriter(output, true)).run("localhost", server.getLocalPort());
                return null;
            });
            server.setSoTimeout(2000);
            try (Socket socket = server.accept()) {
                keyboard.write("jy\n"); keyboard.flush();
                socket.setSoTimeout(2000);
                assertEquals("HELLO version=1|nickname=jy", new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)).readLine());
            }
            client.get(2, TimeUnit.SECONDS);
            assertTrue(output.toString().contains("서버와 연결이 끊겼습니다"));
        }
    }

    @Test void connectionFailureOffersRetryAndCanExit() throws Exception {
        int port;
        try (ServerSocket unused = new ServerSocket(0)) { port = unused.getLocalPort(); }
        StringWriter output = new StringWriter();
        ClientMain.run(new String[]{"localhost", Integer.toString(port)}, new StringReader("y\nn\n"),
                new PrintWriter(output, true));
        assertEquals(2, output.toString().split("서버에 연결할 수 없습니다", -1).length - 1);
        assertTrue(output.toString().contains("다시 시도"));
    }

    @Test void invalidPortShowsUsageWithoutConnecting() throws Exception {
        StringWriter output = new StringWriter();
        ClientMain.run(new String[]{"localhost", "abc"}, new StringReader(""), new PrintWriter(output, true));
        assertTrue(output.toString().contains("포트"));
    }
}
