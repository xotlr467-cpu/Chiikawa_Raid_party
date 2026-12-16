package chiikawa.client;

import static org.junit.jupiter.api.Assertions.*;

import chiikawa.client.console.ConsoleClient;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PipedReader;
import java.io.PipedWriter;
import java.io.PrintWriter;
import java.io.Writer;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** 012: 콘솔의 방장 시작. start → 확인(y/n) → START. 확인 중 조건이 깨지면 보내지 않는다. */
@Timeout(10)
class ConsoleStartTest {
    private interface Script {
        void run(PipedWriter keyboard, LinkedBlockingQueue<String> screen, BufferedReader reader, PrintWriter writer)
                throws Exception;
    }

    private void session(String nickname, Script script) throws Exception {
        try (var input = new PipedReader(); var keyboard = new PipedWriter(input);
             ServerSocket server = new ServerSocket(0); var executor = Executors.newSingleThreadExecutor()) {
            LinkedBlockingQueue<String> screen = new LinkedBlockingQueue<>();
            Writer output = new Writer() {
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
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                PrintWriter writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
                type(keyboard, nickname);
                assertEquals("HELLO version=10|nickname=" + nickname, reader.readLine());
                writer.println("WELCOME nickname=" + nickname);
                script.run(keyboard, screen, reader, writer);
                type(keyboard, "leave");
                assertEquals("LEAVE", reader.readLine());
            }
            client.get(2, TimeUnit.SECONDS);
        }
    }

    private static void type(PipedWriter keyboard, String line) throws Exception {
        keyboard.write(line + "\n");
        keyboard.flush();
    }

    private static void awaitLine(LinkedBlockingQueue<String> screen, String text) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (System.nanoTime() < deadline) {
            String line = screen.poll(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            if (line == null) break;
            if (line.contains(text)) return;
        }
        fail("화면에 표시되지 않았습니다: " + text);
    }

    @Test void leaderStartsOnlyAfterYesAndNoOrEnterSendNothing() throws Exception {
        session("ts", (keyboard, screen, reader, writer) -> {
            writer.println("ROOM_STATE phase=WAITING|players=ts:USAGI:READY,jy:CHIIKAWA:READY|leader=ts");
            awaitLine(screen, "P1 ts (방장) [우사기] 준비완료");
            awaitLine(screen, "모두 준비했습니다. start로 게임을 시작하세요");
            awaitLine(screen, "/ start /");
            type(keyboard, "start");
            awaitLine(screen, "게임을 시작하시겠습니까?");
            type(keyboard, "n");
            awaitLine(screen, "시작을 취소했습니다");
            type(keyboard, "start");
            awaitLine(screen, "게임을 시작하시겠습니까?");
            type(keyboard, "");
            awaitLine(screen, "시작을 취소했습니다");
            type(keyboard, "start");
            awaitLine(screen, "게임을 시작하시겠습니까?");
            type(keyboard, "y");
            // 취소한 두 번은 아무것도 보내지 않았으므로 첫 요청이 START다.
            assertEquals("START", reader.readLine());
            writer.println("ROOM_STATE phase=IN_GAME|players=ts:USAGI:READY,jy:CHIIKAWA:READY|leader=ts");
            writer.println("GAME_START players=ts:USAGI:READY,jy:CHIIKAWA:READY");
            awaitLine(screen, "게임 시작!");
        });
    }

    @Test void nonLeaderAndUnreadyRoomCannotOpenConfirmation() throws Exception {
        session("jy", (keyboard, screen, reader, writer) -> {
            writer.println("ROOM_STATE phase=WAITING|players=ts:USAGI:READY,jy:CHIIKAWA:READY|leader=ts");
            awaitLine(screen, "방장(ts)이 시작하기를 기다리고 있습니다");
            type(keyboard, "start");
            awaitLine(screen, "방장만 게임을 시작할 수 있습니다 (방장: ts)");
            // 방장이 나가면 다음 사람이 물려받는다. 준비 안 된 사람이 있으면 확인을 묻지 않는다.
            writer.println("ROOM_STATE phase=WAITING|players=jy:CHIIKAWA:READY,guest:-:WAIT|leader=jy");
            awaitLine(screen, "P1 jy (방장) [치이카와] 준비완료");
            type(keyboard, "start");
            awaitLine(screen, "모든 참가자가 캐릭터를 고르고 준비해야 시작할 수 있습니다");
            type(keyboard, "unready");
            // start는 아무것도 보내지 않았으므로 다음 요청이 UNREADY다.
            assertEquals("UNREADY", reader.readLine());
        });
    }

    @Test void eligibilityChangeWhileConfirmingCancelsWithoutSending() throws Exception {
        session("ts", (keyboard, screen, reader, writer) -> {
            writer.println("ROOM_STATE phase=WAITING|players=ts:USAGI:READY,jy:CHIIKAWA:READY|leader=ts");
            awaitLine(screen, "모두 준비했습니다");
            type(keyboard, "start");
            awaitLine(screen, "게임을 시작하시겠습니까?");
            writer.println("ROOM_STATE phase=WAITING|players=ts:USAGI:READY,jy:CHIIKAWA:WAIT|leader=ts");
            awaitLine(screen, "시작 조건이 바뀌어 시작 확인을 취소했습니다");
            type(keyboard, "y");
            awaitLine(screen, "알 수 없는 명령입니다");
            type(keyboard, "unready");
            assertEquals("UNREADY", reader.readLine());
        });
    }

    @Test void serverRejectionOfStartIsShown() throws Exception {
        session("ts", (keyboard, screen, reader, writer) -> {
            writer.println("ROOM_STATE phase=WAITING|players=ts:USAGI:READY|leader=ts");
            awaitLine(screen, "모두 준비했습니다");
            type(keyboard, "start");
            awaitLine(screen, "게임을 시작하시겠습니까?");
            type(keyboard, "예");
            assertEquals("START", reader.readLine());
            writer.println("REJECT request=START|code=NOT_ALL_READY|message=모든 참가자가 캐릭터를 고르고 준비해야 시작할 수 있습니다");
            awaitLine(screen, "모든 참가자가 캐릭터를 고르고 준비해야 시작할 수 있습니다");
        });
    }
}
