package chiikawa.client;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;

@Timeout(10)
class HeartbeatConnectionTest {
    @Test void measuresOnlyMatchedPongAndKeepsItOutOfGameMessages() throws Exception {
        try (var server = new ServerSocket(0); var c = new ServerConnection(new HeartbeatSettings(100, 1000))) {
            var rtts = new LinkedBlockingQueue<Long>(); var messages = new LinkedBlockingQueue<Message>();
            c.setLatencyListener(rtts::add); c.setMessageListener(messages::add);
            c.connect("localhost", server.getLocalPort());
            try (var peer = server.accept()) {
                peer.setSoTimeout(2000);
                var reader = new BufferedReader(new InputStreamReader(peer.getInputStream(), StandardCharsets.UTF_8));
                var writer = new PrintWriter(peer.getOutputStream(), true, StandardCharsets.UTF_8);
                var ping = new MessageCodec().decode(reader.readLine());
                assertEquals(MessageType.PING, ping.type());
                writer.println("PONG token=999999");
                assertNull(rtts.poll(30, TimeUnit.MILLISECONDS));
                writer.println("PONG token=" + ping.fields().get(Message.TOKEN));
                assertNotNull(rtts.poll(1, TimeUnit.SECONDS)); assertTrue(c.lastRttMs().isPresent());
                writer.println("PONG token=" + ping.fields().get(Message.TOKEN));
                assertNull(rtts.poll(30, TimeUnit.MILLISECONDS)); assertTrue(messages.isEmpty());
            }
        }
    }
    @Test void silentServerDisconnectsOnceEvenWhileWeKeepSending() throws Exception {
        try (var server = new ServerSocket(0); var c = new ServerConnection(new HeartbeatSettings(30, 180))) {
            var done = new CountDownLatch(1); var count = new AtomicInteger();
            c.setDisconnectListener(() -> { count.incrementAndGet(); done.countDown(); });
            c.connect("localhost", server.getLocalPort());
            try (var peer = server.accept()) {
                assertTrue(done.await(2, TimeUnit.SECONDS)); c.close();
                assertEquals(1, count.get()); assertTrue(c.lastRttMs().isEmpty());
            }
        }
    }
    @Test void delayedOlderPongCannotOverwriteNewerMeasurement() throws Exception {
        try (var server = new ServerSocket(0); var c = new ServerConnection(new HeartbeatSettings(40, 1000))) {
            var rtts = new LinkedBlockingQueue<Long>(); c.setLatencyListener(rtts::add);
            c.connect("localhost", server.getLocalPort());
            try (var peer = server.accept()) {
                peer.setSoTimeout(2000);
                var reader = new BufferedReader(new InputStreamReader(peer.getInputStream(), StandardCharsets.UTF_8));
                var writer = new PrintWriter(peer.getOutputStream(), true, StandardCharsets.UTF_8);
                String older = reader.readLine(); String newer = reader.readLine();
                writer.println(newer.replace("PING", "PONG"));
                assertNotNull(rtts.poll(1, TimeUnit.SECONDS));
                var measured = c.lastRttMs(); writer.println(older.replace("PING", "PONG"));
                assertNull(rtts.poll(60, TimeUnit.MILLISECONDS)); assertEquals(measured, c.lastRttMs());
            }
        }
    }
    @Test void anyCompleteServerMessageRestartsDeadlineButPartialLineDoesNot() throws Exception {
        try (var server = new ServerSocket(0); var c = new ServerConnection(new HeartbeatSettings(50, 500))) {
            var done = new CountDownLatch(1); var messages = new LinkedBlockingQueue<Message>();
            c.setDisconnectListener(done::countDown); c.setMessageListener(messages::add);
            c.connect("localhost", server.getLocalPort());
            try (var peer = server.accept()) {
                var writer = new PrintWriter(peer.getOutputStream(), true, StandardCharsets.UTF_8);
                for (int i = 0; i < 4; i++) {
                    Thread.sleep(180); writer.println("READY");
                    assertEquals(Message.ready(), messages.poll(1, TimeUnit.SECONDS));
                    assertEquals(1, done.getCount());
                }
                writer.print("PONG token=1"); writer.flush();
                assertTrue(done.await(2, TimeUnit.SECONDS));
            }
        }
    }
    @Test void explicitCloseCancelsBothTimersAndDoesNotNotify() throws Exception {
        try (var server = new ServerSocket(0); var c = new ServerConnection(new HeartbeatSettings(100, 200))) {
            var done = new CountDownLatch(1); c.setDisconnectListener(done::countDown);
            c.connect("localhost", server.getLocalPort());
            try (var peer = server.accept()) {
                c.close(); peer.setSoTimeout(1000);
                assertEquals(-1, peer.getInputStream().read());
                assertFalse(done.await(350, TimeUnit.MILLISECONDS));
            }
        }
    }
}
