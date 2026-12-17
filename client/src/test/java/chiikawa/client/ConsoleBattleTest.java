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
            + "|monster=큰괴물:80:80:0:0:PUNCH"
            + "|players=ts:USAGI:30:30:0:0:3:5:5:0:ALIVE,jy:CHIIKAWA:40:40:0:0:0:0:10:0:ALIVE";

    static final class Console implements AutoCloseable {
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
            type("jy"); assertEquals("HELLO version=10|nickname=jy", received.readLine());
            sent.println("WELCOME nickname=jy");
            sent.println("ROOM_STATE phase=WAITING|players=ts:USAGI:WAIT,jy:CHIIKAWA:WAIT|leader=ts");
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
            sent.println("ROOM_STATE phase=IN_GAME|players=ts:USAGI:READY,jy:CHIIKAWA:READY|leader=ts");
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
            console.await("지도를 기다리고 있습니다");
            console.type("status"); console.await("전투 상태를 기다리고 있습니다");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test void handDisplaysCardDefinitionsAndPlayPreservesServerOwnershipOfRules() throws Exception {
        try (Console console = new Console()) {
            console.startBattle(); // 현재 내 차례가 아니며 기력은 0이어도 요청을 전송한다.
            console.sent.println("HAND cards=c7:COMBO,c12:GUARD");
            console.sent.println(STATE.replace("round=1", "round=2"));
            console.await("라운드 2"); console.await("명령 안내:"); // TCP에서 HAND 뒤 상태까지 처리됨.
            console.type("hand");
            console.await("7번 연타 (기력 1) - 피해 3 × 2번");
            console.await("12번 막기 (기력 1) - 보호막 6");
            console.type("play c7"); assertEquals("PLAY card=c7", console.received.readLine());
            console.type("play 7"); assertEquals("PLAY card=c7", console.received.readLine());
            console.type("play 12번 ts"); assertEquals("PLAY card=c12|target=ts", console.received.readLine());
            console.type("play RESCUE jy"); assertEquals("PLAY card=RESCUE|target=jy", console.received.readLine());
            console.sent.println("REJECT request=PLAY|code=NOT_YOUR_TURN|message=먼저 서버 차례를 기다리세요");
            console.await("먼저 서버 차례를 기다리세요");
            console.type("play c12 ts"); assertEquals("PLAY card=c12|target=ts", console.received.readLine());
            console.type("play c999 nobody"); assertEquals("PLAY card=c999|target=nobody", console.received.readLine());
            console.type("PlAy C7 Ts"); assertEquals("PLAY card=C7|target=Ts", console.received.readLine());
            console.type("hand"); console.await("7번 연타"); console.await("12번 막기");
            console.type("play c7 a|b"); console.await("메시지 형식이 올바르지 않습니다");
            console.type("play"); console.type("play c7 ts extra");
            console.await("사용법: play <번호> [닉네임]");
            console.await("사용법: play <번호> [닉네임]");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test void ownTurnAutomaticallyShowsHandAndCardLogUsesServerNumbers() throws Exception {
        try (Console console = new Console()) {
            console.startBattle();
            console.sent.println("HAND cards=c7:COMBO");
            console.sent.println(STATE.replace("turn=ts", "turn=jy"));
            console.await("7번 연타 (기력 1) - 피해 3 × 2번");
            console.sent.println("HAND cards=c8:DODGE");
            console.sent.println(STATE.replace("turn=ts", "turn=jy").replace("round=1", "round=2"));
            console.await("8번 피하기 (기력 1) - 자신 보호막 6"); // 같은 사람이 다음 라운드를 시작해도 자동 표시.
            console.sent.println("BATTLE_LOG actor=jy|action=COMBO|effects=@MONSTER:DAMAGE:3,@MONSTER:DAMAGE:2");
            console.await("jy: 연타 → 큰괴물 피해 3, 2"); // 설명의 3×2가 아니라 서버가 보낸 실피해다.
            console.sent.println("HAND cards=");
            console.sent.println(STATE.replace("round=1", "round=3"));
            console.await("라운드 3"); console.await("명령 안내:");
            console.type("hand"); console.await("손패가 비어 있습니다");
            console.sent.println("BATTLE_LOG actor=ts|action=GUARD|effects=jy:SHIELD:6");
            console.await("ts: 막기 → jy 보호막 6");
            console.sent.println("BATTLE_LOG actor=ts|action=HALF_HALF|effects=@MONSTER:BLOCKED:5,@MONSTER:DAMAGE:2,ts:SHIELD:5");
            console.await("ts: 반반 → 큰괴물 보호막 흡수 5, 큰괴물 피해 2, ts 보호막 5");
            console.type("help");
            String help = console.await("명령:");
            assertTrue(help.contains("hand")); assertTrue(help.contains("play"));
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test void monsterIntentAndDownOrDisconnectedPlayersUseServerState() throws Exception {
        try (Console console = new Console()) {
            console.startBattle();
            console.sent.println(STATE.replace("turn=ts", "turn=guest").replace("0:0:PUNCH", "10:3:CHARGE")
                    .replace("ts:USAGI:30:30:0:0:3:5:5:0:ALIVE", "ts:USAGI:0:30:0:0:0:0:5:5:DOWN")
                    .replace("jy:CHIIKAWA:40:40:0:0:0:0:10:0:ALIVE", "jy:CHIIKAWA:0:40:0:0:0:0:10:0:LEFT")
                    + ",guest:HACHIWARE:35:35:0:0:3:5:5:0:ALIVE");
            console.await("다음 행동: 힘 모으기 (보호막 10, 다음 공격 +3)");
            console.await("P1 ts [우사기] HP 0/30 보호막 0 기력 0 손패 0 | 쓰러짐");
            console.await("P2 jy [치이카와] HP 0/40 보호막 0 기력 0 손패 0 | 연결 끊김(쓰러짐)");
        }
    }

    @Test void finalOutcomeShowsLastStateAndOnlyLeaveCanBeSent() throws Exception {
        for (String outcome : java.util.List.of("VICTORY", "DEFEAT")) {
            try (Console console = new Console()) {
                console.startBattle();
                String finalState = STATE.replace("turn=ts", "turn=").replace("60000", "0").replace("ONGOING", outcome);
                finalState = outcome.equals("VICTORY") ? finalState.replace("80:80", "0:80")
                        : finalState.replace("ts:USAGI:30:30:0:0:3:5:5:0:ALIVE", "ts:USAGI:0:30:0:0:0:0:5:5:DOWN")
                                .replace("jy:CHIIKAWA:40:40:0:0:0:0:10:0:ALIVE", "jy:CHIIKAWA:0:40:0:0:0:0:10:0:DOWN");
                console.sent.println(finalState);
                console.sent.println("BATTLE_END result=" + outcome);
                console.await(outcome.equals("VICTORY") ? "전투 승리!" : "전투 패배…");
                // 004: 판의 끝은 RUN_STATE로 안다.
                console.sent.println("RUN_STATE phase=" + outcome + "|floor=5|node=5-1|path=1-1,2-1,3-1,4-1,5-1"
                        + "|options=|votes=|waiting=|timeLeftMs=0|totalRounds=17");
                console.await(outcome.equals("VICTORY") ? "최종 승리!" : "패배… 5층에서 모두 쓰러졌습니다");
                assertEquals("지나온 길: 1-1 → 2-1 → 3-1 → 4-1 → 5-1", console.await("지나온 길"));
                assertEquals("총 라운드: 17", console.await("총 라운드"));
                String help = console.await("명령 안내:");
                assertTrue(help.contains("leave")); assertFalse(help.contains("play")); assertFalse(help.contains("end"));
                console.type("end"); console.type("play c7"); console.type("hand"); console.type("help");
                console.await("판이 끝났습니다. say <내용>으로 대화하거나 leave로 나갈 수 있습니다");
                console.type("leave"); assertEquals("LEAVE", console.received.readLine());
            }
        }
    }

    @Test void timeoutUsesTheSameKoreanSentenceAsWindowLogs() throws Exception {
        try (Console console = new Console()) {
            console.startBattle();
            console.sent.println("BATTLE_LOG actor=jy|action=TIMEOUT|effects=");
            assertEquals("jy: 시간 초과", console.await("시간 초과"));
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }
}
