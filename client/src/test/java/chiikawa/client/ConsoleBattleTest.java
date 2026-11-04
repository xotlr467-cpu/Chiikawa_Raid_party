package chiikawa.client;

import chiikawa.client.console.ConsoleClient;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.*;

/** 콘솔 입력과 서버 메시지를 번갈아 보내 요청과 화면 출력을 검증한다. */
@Timeout(10)
class ConsoleBattleTest {
    private static final String STATE = "BATTLE_STATE round=1|turn=ts|timeLeftMs=60000|result=ONGOING"
            + "|monster=큰괴물:80:80:0:0:CLAW"
            + "|players=ts:USAGI:30:30:0:0:3:5:5:0:ALIVE,jy:CHIIKAWA:40:40:0:0:0:0:10:0:ALIVE";

    private static final class Console implements AutoCloseable {
        final PipedReader input = new PipedReader();
        final PipedWriter keyboard = new PipedWriter(input);
        final ServerSocket server = new ServerSocket(0);
        final ExecutorService executor = Executors.newSingleThreadExecutor();
        final LinkedBlockingQueue<String> screen = new LinkedBlockingQueue<>();
        final Future<?> client;
        final Socket socket;
        final BufferedReader received;
        final PrintWriter sent;

        Console() throws Exception {
            Writer output = new Writer() {
                private final StringBuilder line = new StringBuilder();
                public void write(char[] chars, int offset, int length) {
                    for (int i = offset; i < offset + length; i++) {
                        if (chars[i] == '\n') {
                            screen.add(line.toString().replace("\r", "")); line.setLength(0);
                        } else { line.append(chars[i]); }
                    }
                }
                public void flush() {}
                public void close() {}
            };
            client = executor.submit(() -> {
                new ConsoleClient(input, new PrintWriter(output, true)).run("localhost", server.getLocalPort());
                return null;
            });
            server.setSoTimeout(2000);
            socket = server.accept(); socket.setSoTimeout(2000);
            received = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            sent = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
            await("닉네임을 입력");
            type("jy"); assertEquals("HELLO version=1|nickname=jy", received.readLine());
            sent.println("WELCOME nickname=jy");
            sent.println("ROOM_STATE phase=WAITING|players=ts:USAGI:WAIT,jy:CHIIKAWA:WAIT");
            await("명령 안내:");
        }
        void type(String command) throws Exception { keyboard.write(command + "\n"); keyboard.flush(); }
        String await(String text) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (System.nanoTime() < deadline) {
                String line = screen.poll(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                if (line != null && line.contains(text)) { return line; }
            }
            fail("화면에 표시되지 않았습니다: " + text); return "";
        }
        void startBattle() throws Exception {
            sent.println("ROOM_STATE phase=IN_GAME|players=ts:USAGI:READY,jy:CHIIKAWA:READY");
            sent.println("GAME_START players=ts:USAGI:READY,jy:CHIIKAWA:READY");
            sent.println(STATE);
            await("라운드 1 | 차례: ts");
            await("큰괴물 HP 80/80 보호막 0");
            await("P1 ts [우사기] HP 30/30 보호막 0 기력 3 손패 5");
            await("P2 jy [치이카와] HP 40/40 보호막 0 기력 0 손패 0");
            await("명령 안내:");
        }
        public void close() throws Exception {
            socket.close(); keyboard.close();
            try { client.get(2, TimeUnit.SECONDS); }
            finally { input.close(); server.close(); executor.shutdownNow(); }
        }
    }

    @Test void displaysServerStateAndSendsEndEvenOutsideOwnTurnWithoutPredictingNextTurn() throws Exception {
        try (Console console = new Console()) {
            console.startBattle();
            console.type("end");
            assertEquals("END_TURN", console.received.readLine());
            assertNull(console.screen.poll());
            console.sent.println("REJECT request=END_TURN|code=NOT_YOUR_TURN|message=서버가 정한 차례가 아닙니다");
            console.await("서버가 정한 차례가 아닙니다");
            console.type("status");
            console.await("라운드 1 | 차례: ts");
            console.await("명령 안내:");
            console.sent.println(STATE.replace("turn=ts", "turn=jy").replace("round=1", "round=2"));
            console.await("라운드 2 | 차례: jy");
            console.await("명령 안내:");
            console.type("end"); assertEquals("END_TURN", console.received.readLine());
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test void statusUsesLatestServerTimeAndBattleHelpSuppressesLobbyCommands() throws Exception {
        try (Console console = new Console()) {
            console.startBattle();
            console.sent.println(STATE.replace("60000", "0").replace("80:80", "74:80"));
            console.await("남은 시간 0초");
            console.await("큰괴물 HP 74/80");
            console.await("명령 안내:");
            console.type("status");
            console.await("남은 시간 0초"); console.await("큰괴물 HP 74/80"); console.await("명령 안내:");
            console.type("help");
            String help = console.await("end (턴 종료)");
            assertTrue(help.contains("status")); assertFalse(help.contains("select"));
            console.type("ready"); console.type("select usagi"); console.type("end extra");
            console.type("leave");
            assertEquals("LEAVE", console.received.readLine()); // 로비 명령과 형식 오류는 전송하지 않는다.
        }
    }

    @Test void statusBeforeFirstBattleStateDoesNotInventRoundOrCrash() throws Exception {
        try (Console console = new Console()) {
            console.sent.println("GAME_START players=ts:USAGI:READY,jy:CHIIKAWA:READY");
            console.await("전투 상태를 기다리고 있습니다");
            console.type("status"); console.await("전투 상태를 기다리고 있습니다");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }
}
