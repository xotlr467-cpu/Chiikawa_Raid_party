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
import java.util.concurrent.LinkedBlockingQueue;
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
            assertEquals("HELLO version=10|nickname=지용", reader.readLine());
            writer.println("WELCOME nickname=지용");
            writer.println("ROOM_STATE phase=WAITING|players=태식:USAGI:READY,지용:-:WAIT|leader=태식");
            assertEquals("LEAVE", reader.readLine());
        });
        assertTrue(output.contains("닉네임은 1~12자"));
        assertTrue(output.contains("다른 컴퓨터의 서버면 서버 창에 보이는 주소"));
        assertTrue(output.contains("run-client.bat <주소> <포트>"));
        assertTrue(output.contains("이 컴퓨터의 서버는 localhost"));
        assertTrue(output.contains("입장 완료: 지용"));
        assertTrue(output.contains("P1 태식 (방장) [우사기] 준비완료"));
        assertTrue(output.contains("P2 지용 [미선택] 준비안됨"));
        assertTrue(output.contains("help"));
        assertFalse(output.contains("서버와 연결이 끊겼습니다"));
    }

    @Test void rejectedNicknamePromptsAgainOnSameConnection() throws Exception {
        String output = run("ts\njy\nleave\n", (reader, writer) -> {
            assertEquals("HELLO version=10|nickname=ts", reader.readLine());
            writer.println("REJECT request=HELLO|code=NICKNAME_TAKEN|message=다른 닉네임을 골라주세요");
            assertEquals("HELLO version=10|nickname=jy", reader.readLine());
            writer.println("WELCOME nickname=jy");
            writer.println("ROOM_STATE phase=WAITING|players=jy:-:WAIT|leader=jy");
            assertEquals("LEAVE", reader.readLine());
        });
        assertTrue(output.contains("다른 닉네임을 골라주세요"));
        assertTrue(output.contains("입장 완료: jy"));
    }

    @Test void fullRoomShowsServerReasonAndExitsWithoutSendingMoreInput() throws Exception {
        String output = run("jy\nleave\n", (reader, writer) -> {
            assertEquals("HELLO version=10|nickname=jy", reader.readLine());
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
                assertEquals("HELLO version=10|nickname=jy", new BufferedReader(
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

    @Test void selectionIsSentAsRequestAndOnlyServerSnapshotsChangeDisplay() throws Exception {
        try (var input = new java.io.PipedReader(); var keyboard = new java.io.PipedWriter(input);
             ServerSocket server = new ServerSocket(0); var executor = Executors.newSingleThreadExecutor()) {
            LinkedBlockingQueue<String> screen = new LinkedBlockingQueue<>();
            java.io.Writer output = new java.io.Writer() {
                private final StringBuilder line = new StringBuilder();
                @Override public void write(char[] chars, int offset, int length) {
                    for (int i = offset; i < offset + length; i++) {
                        if (chars[i] == '\n') { screen.add(line.toString().replace("\r", "")); line.setLength(0); }
                        else { line.append(chars[i]); }
                    }
                }
                @Override public void flush() {}
                @Override public void close() {}
            };
            var client = executor.submit(() -> {
                new ConsoleClient(input, new PrintWriter(output, true)).run("localhost", server.getLocalPort());
                return null;
            });
            server.setSoTimeout(2000);
            try (Socket socket = server.accept()) {
                socket.setSoTimeout(2000);
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                PrintWriter writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
                keyboard.write("jy\n"); keyboard.flush();
                assertEquals("HELLO version=10|nickname=jy", reader.readLine());
                writer.println("WELCOME nickname=jy");
                writer.println("ROOM_STATE phase=WAITING|players=ts:CHIIKAWA:WAIT,jy:-:WAIT|leader=ts");
                awaitLine(screen, "치이카와 (방어 · 회복) - ts 선택");
                awaitLine(screen, "우사기 (공격 · 연타) - 선택 가능");
                awaitLine(screen, "명령 안내:");
                keyboard.write("ready\n"); keyboard.flush();
                assertEquals("READY", reader.readLine());
                assertNull(screen.poll());
                writer.println("REJECT request=READY|code=NO_CHARACTER|message=캐릭터를 먼저 선택하세요");
                awaitLine(screen, "캐릭터를 먼저 선택하세요");
                keyboard.write("select\nselect unknown\nselect usagi extra\nhelp\nselect UsAgI\n"); keyboard.flush();
                assertEquals("SELECT character=USAGI", reader.readLine());
                awaitLine(screen, "사용법: select <chiikawa|hachiware|usagi>");
                awaitLine(screen, "사용법: select <chiikawa|hachiware|usagi>");
                awaitLine(screen, "사용법: select <chiikawa|hachiware|usagi>");
                awaitLine(screen, "select <chiikawa|hachiware|usagi>");
                // 요청을 보냈다는 이유만으로 선택 상태를 미리 그리지 않는다.
                assertNull(screen.poll());
                writer.println("ROOM_STATE phase=WAITING|players=ts:CHIIKAWA:WAIT,jy:USAGI:WAIT|leader=ts");
                awaitLine(screen, "P2 jy [우사기] 준비안됨");
                awaitLine(screen, "우사기 (공격 · 연타) - jy 선택");
                keyboard.write("select chiikawa\n"); keyboard.flush();
                assertEquals("SELECT character=CHIIKAWA", reader.readLine());
                writer.println("REJECT request=SELECT|code=CHARACTER_TAKEN|message=태식이 먼저 선택했습니다");
                awaitLine(screen, "태식이 먼저 선택했습니다");
                keyboard.write("select hachiware\n"); keyboard.flush();
                assertEquals("SELECT character=HACHIWARE", reader.readLine());
                writer.println("ROOM_STATE phase=WAITING|players=ts:CHIIKAWA:WAIT,jy:HACHIWARE:WAIT|leader=ts");
                awaitLine(screen, "하치와레 (균형 · 강화) - jy 선택");
                awaitLine(screen, "우사기 (공격 · 연타) - 선택 가능");
                awaitLine(screen, "명령 안내:");
                keyboard.write("ready\n"); keyboard.flush();
                assertEquals("READY", reader.readLine());
                assertNull(screen.poll());
                writer.println("ROOM_STATE phase=WAITING|players=ts:CHIIKAWA:WAIT,jy:HACHIWARE:READY|leader=ts");
                awaitLine(screen, "P2 jy [하치와레] 준비완료");
                awaitLine(screen, "명령 안내:");
                keyboard.write("unready\n"); keyboard.flush();
                assertEquals("UNREADY", reader.readLine());
                assertNull(screen.poll());
                writer.println("ROOM_STATE phase=WAITING|players=ts:CHIIKAWA:WAIT,jy:HACHIWARE:WAIT|leader=ts");
                awaitLine(screen, "P2 jy [하치와레] 준비안됨");
                keyboard.write("leave\n"); keyboard.flush();
                assertEquals("LEAVE", reader.readLine());
            }
            client.get(2, TimeUnit.SECONDS);
        }
    }

    @Test void readyAndUnreadyAreRequestsAndRejectionsUseServerMessage() throws Exception {
        String output = run("jy\nready\nunready\nleave\n", (reader, writer) -> {
            assertEquals("HELLO version=10|nickname=jy", reader.readLine());
            writer.println("WELCOME nickname=jy");
            writer.println("ROOM_STATE phase=WAITING|players=jy:-:WAIT|leader=jy");
            assertEquals("READY", reader.readLine());
            writer.println("REJECT request=READY|code=NO_CHARACTER|message=캐릭터를 먼저 선택하세요");
            assertEquals("UNREADY", reader.readLine());
            assertEquals("LEAVE", reader.readLine());
        });
        assertTrue(output.contains("ready"));
        assertTrue(output.contains("unready"));
        assertFalse(output.contains("게임 시작!"));
    }

    @Test void serverStartDisplaysOrderedCharactersAndReplacesLobbyHelp() throws Exception {
        // GAME_START가 처음부터 도착한 경우에도 서버가 보낸 참가자 목록으로 그린다.
        String output = run("jy\nhelp\nselect usagi\nready\nunready\nleave\n", (reader, writer) -> {
            assertEquals("HELLO version=10|nickname=jy", reader.readLine());
            writer.println("WELCOME nickname=jy");
            writer.println("GAME_START players=ts:USAGI:READY,jy:CHIIKAWA:READY");
            assertEquals("LEAVE", reader.readLine());
        });
        assertTrue(output.contains("게임 시작!"));
        assertTrue(output.contains("P1 ts - 우사기"));
        assertTrue(output.contains("P2 jy - 치이카와"));
        assertTrue(output.contains("지도를 기다리고 있습니다"));
        assertFalse(output.contains("명령: select"));
    }

    @Test void inGameSnapshotDoesNotOfferCharacterSelection() throws Exception {
        String output = run("jy\nhelp\nleave\n", (reader, writer) -> {
            assertEquals("HELLO version=10|nickname=jy", reader.readLine());
            writer.println("WELCOME nickname=jy");
            writer.println("ROOM_STATE phase=IN_GAME|players=jy:CHIIKAWA:READY|leader=jy");
            assertEquals("LEAVE", reader.readLine());
        });
        assertTrue(output.contains("P1 jy (방장) [치이카와] 준비완료"));
        assertTrue(output.contains("지도를 기다리고 있습니다"));
        assertFalse(output.contains("선택 가능"));
        assertFalse(output.contains("명령 안내: select"));
    }

    private static void awaitLine(LinkedBlockingQueue<String> screen, String text) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (System.nanoTime() < deadline) {
            String line = screen.poll(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            if (line == null) { break; }
            if (line.contains(text)) { return; }
        }
        fail("화면에 표시되지 않았습니다: " + text);
    }
}
