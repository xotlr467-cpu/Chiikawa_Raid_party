package chiikawa.client;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.client.console.ConsoleClient;
import chiikawa.common.protocol.Protocol;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Timeout(10)
class ConsoleChatTest {
    @ParameterizedTest @ValueSource(strings = {"WAITING", "VICTORY", "DEFEAT", "VOTE", "REWARD", "UPGRADE", "BATTLE"})
    void sayWorksInEveryPhaseAndReceivedTextIsPrinted(String phase) throws Exception {
        try (var server = new ServerSocket(0); var executor = Executors.newSingleThreadExecutor();
             var input = new PipedReader(); var keyboard = new PipedWriter(input)) {
            var output = new StringWriter();
            var phaseSeen = new CountDownLatch(1);
            var client = executor.submit(() -> {
                var printer = new PrintWriter(output, true) {
                    @Override public void println(String line) {
                        super.println(line);
                        if (line.equals("[jy] 반가워 = 좋아!")) phaseSeen.countDown();
                    }
                };
                new ConsoleClient(input, printer).run("localhost", server.getLocalPort()); return null;
            });
            keyboard.write("ts\n"); keyboard.flush();
            try (var socket = server.accept()) {
                socket.setSoTimeout(2000);
                var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                var writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
                assertEquals("HELLO version=" + Protocol.VERSION + "|nickname=ts", reader.readLine());
                writer.println("WELCOME nickname=ts");
                writer.println("ROOM_STATE phase=WAITING|players=ts:-:WAIT|leader=ts");
                if (!phase.equals("WAITING")) writer.println("RUN_STATE phase=" + phase
                        + "|floor=1|node=1-1|path=|options=1-1|votes=|waiting=|timeLeftMs=0|totalRounds=1");
                writer.println("CHAT_MESSAGE nickname=jy|text=반가워 = 좋아!");
                assertTrue(phaseSeen.await(2, TimeUnit.SECONDS));
                keyboard.write("say\nsay a|b\nSaY 안녕 = 좋아!\n"); keyboard.flush();
                assertEquals("CHAT text=안녕 = 좋아!", reader.readLine());
                keyboard.write("leave\n"); keyboard.flush();
                assertEquals("LEAVE", reader.readLine());
                client.get(2, TimeUnit.SECONDS);
            }
            assertTrue(output.toString().contains("[jy] 반가워 = 좋아!"));
            assertTrue(output.toString().contains("사용법: say <내용>"));
            assertTrue(output.toString().contains("메시지 형식이 올바르지 않습니다"));
        }
    }
}
