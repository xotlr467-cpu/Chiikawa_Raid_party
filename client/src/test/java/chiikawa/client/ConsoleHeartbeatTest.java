package chiikawa.client;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.client.console.ConsoleClient;
import chiikawa.common.protocol.HeartbeatSettings;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;

@Timeout(10)
class ConsoleHeartbeatTest {
    @Test void pingPrintsLatestMeasuredRtt() throws Exception {
        try (var server = new ServerSocket(0); var executor = Executors.newSingleThreadExecutor();
             var input = new PipedReader(); var keyboard = new PipedWriter(input)) {
            var output = new StringWriter();
            var measured = new CountDownLatch(1);
            var printer = new PrintWriter(output, true) {
                @Override public void println(String line) {
                    super.println(line);
                    if (line.matches("응답 [0-9]+ms")) measured.countDown();
                }
            };
            var client = executor.submit(() -> { new ConsoleClient(input, printer, new HeartbeatSettings(30, 1500))
                    .run("localhost", server.getLocalPort()); return null; });
            keyboard.write("ts\n"); keyboard.flush();
            try (var socket = server.accept()) {
                socket.setSoTimeout(2000);
                var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                var writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
                String line;
                do { line = reader.readLine(); if (line.startsWith("PING")) writer.println(line.replace("PING", "PONG")); }
                while (!line.startsWith("HELLO"));
                writer.println("WELCOME nickname=ts"); writer.println("ROOM_STATE phase=WAITING|players=ts:-:WAIT|leader=ts");
                do { line = reader.readLine(); } while (!line.startsWith("PING"));
                writer.println(line.replace("PING", "PONG"));
                // 응답 수신과 키보드 이벤트는 별개이므로 수신 스레드가 반영할 여유를 준다.
                Thread.sleep(80); keyboard.write("ping\n"); keyboard.flush();
                assertTrue(measured.await(2, TimeUnit.SECONDS));
                keyboard.write("leave\n"); keyboard.flush();
                do { line = reader.readLine(); } while (line != null && !line.equals("LEAVE"));
                assertEquals("LEAVE", line); client.get(2, TimeUnit.SECONDS);
            }
        }
    }
    @Test void pingPrintsMeasurementStateAndHelpDescribesIt() throws Exception {
        try (var server = new ServerSocket(0); var executor = Executors.newSingleThreadExecutor();
             var input = new PipedReader(); var keyboard = new PipedWriter(input)) {
            var output = new StringWriter();
            var client = executor.submit(() -> { new ConsoleClient(input, new PrintWriter(output, true))
                    .run("localhost", server.getLocalPort()); return null; });
            keyboard.write("ts\n"); keyboard.flush();
            try (var socket = server.accept()) {
                socket.setSoTimeout(2000);
                var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                assertTrue(reader.readLine().startsWith("HELLO version=10"));
                var writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
                writer.println("WELCOME nickname=ts"); writer.println("ROOM_STATE phase=WAITING|players=ts:-:WAIT|leader=ts");
                keyboard.write("ping\nhelp\nleave\n"); keyboard.flush();
                assertEquals("LEAVE", reader.readLine()); client.get(2, TimeUnit.SECONDS);
            }
            assertTrue(output.toString().contains("응답 측정 중"));
            assertTrue(output.toString().contains("ping (응답 속도)"));
        }
    }
}
