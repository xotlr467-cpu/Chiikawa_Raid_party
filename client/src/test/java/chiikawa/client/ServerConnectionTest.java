package chiikawa.client;

import chiikawa.common.protocol.Message;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class ServerConnectionTest {
    @Test void exchangesUtf8MessagesAndReportsRemoteDisconnectOnce() throws Exception {
        try (ServerSocket server = new ServerSocket(0);
             ServerConnection connection = new ServerConnection()) {
            LinkedBlockingQueue<Message> received = new LinkedBlockingQueue<>();
            CountDownLatch disconnected = new CountDownLatch(1);
            AtomicInteger disconnectCount = new AtomicInteger();
            connection.setMessageListener(received::add);
            connection.setDisconnectListener(() -> { disconnectCount.incrementAndGet(); disconnected.countDown(); });
            connection.connect("localhost", server.getLocalPort());
            try (Socket peer = server.accept()) {
                peer.setSoTimeout(2000);
                connection.send(Message.hello("지용"));
                BufferedReader reader = new BufferedReader(new InputStreamReader(peer.getInputStream(), StandardCharsets.UTF_8));
                assertEquals("HELLO version=10|nickname=지용", reader.readLine());
                peer.getOutputStream().write("WELCOME nickname=지용\r\nREADY\n".getBytes(StandardCharsets.UTF_8));
                peer.getOutputStream().flush();
                assertEquals(Message.welcome("지용"), received.poll(2, TimeUnit.SECONDS));
                assertEquals(Message.ready(), received.poll(2, TimeUnit.SECONDS));
            }
            assertTrue(disconnected.await(2, TimeUnit.SECONDS));
            connection.close();
            assertEquals(1, disconnectCount.get());
            assertThrows(java.io.IOException.class, () -> connection.send(Message.ready()));
        }
    }

    @Test void invalidServerFrameClosesConnectionAndNotifiesListener() throws Exception {
        try (ServerSocket server = new ServerSocket(0);
             ServerConnection connection = new ServerConnection()) {
            CountDownLatch disconnected = new CountDownLatch(1);
            connection.setDisconnectListener(disconnected::countDown);
            connection.connect("localhost", server.getLocalPort());
            try (Socket peer = server.accept()) {
                peer.getOutputStream().write(("REJECT message=" + "가".repeat(400) + "\n").getBytes(StandardCharsets.UTF_8));
                peer.getOutputStream().flush();
                assertTrue(disconnected.await(2, TimeUnit.SECONDS));
                peer.setSoTimeout(2000);
                assertEquals(-1, peer.getInputStream().read());
            }
        }
    }

    @Test void oversizedUnterminatedFrameCannotKeepReaderGrowing() throws Exception {
        try (ServerSocket server = new ServerSocket(0);
             ServerConnection connection = new ServerConnection()) {
            CountDownLatch disconnected = new CountDownLatch(1);
            connection.setDisconnectListener(disconnected::countDown);
            connection.connect("localhost", server.getLocalPort());
            try (Socket peer = server.accept()) {
                peer.getOutputStream().write("x".repeat(2048).getBytes(StandardCharsets.UTF_8));
                peer.getOutputStream().flush();
                assertTrue(disconnected.await(2, TimeUnit.SECONDS));
            }
        }
    }

    @Test void unknownServerCommandIsSkippedWithoutDisconnecting() throws Exception {
        try (ServerSocket server = new ServerSocket(0);
             ServerConnection connection = new ServerConnection()) {
            LinkedBlockingQueue<Message> received = new LinkedBlockingQueue<>();
            CountDownLatch disconnected = new CountDownLatch(1);
            connection.setMessageListener(received::add);
            connection.setDisconnectListener(disconnected::countDown);
            connection.connect("localhost", server.getLocalPort());
            try (Socket peer = server.accept()) {
                // 서버가 나중에 추가한 종류(예: 전투 메시지)는 건너뛰고 다음 메시지를 계속 받는다.
                peer.getOutputStream().write("TURN_START player=태식\nWELCOME nickname=지용\n"
                        .getBytes(StandardCharsets.UTF_8));
                peer.getOutputStream().flush();
                assertEquals(Message.welcome("지용"), received.poll(2, TimeUnit.SECONDS));
                assertEquals(1, disconnected.getCount());
            }
        }
    }

    @Test void listenerFailureClosesConnectionAndNotifies() throws Exception {
        try (ServerSocket server = new ServerSocket(0);
             ServerConnection connection = new ServerConnection()) {
            CountDownLatch disconnected = new CountDownLatch(1);
            connection.setMessageListener(message -> { throw new IllegalStateException("화면 버그"); });
            connection.setDisconnectListener(disconnected::countDown);
            connection.connect("localhost", server.getLocalPort());
            try (Socket peer = server.accept()) {
                peer.getOutputStream().write("READY\n".getBytes(StandardCharsets.UTF_8));
                peer.getOutputStream().flush();
                assertTrue(disconnected.await(2, TimeUnit.SECONDS));
            }
        }
    }

    @Test void voluntaryCloseDoesNotReportDisconnect() throws Exception {
        try (ServerSocket server = new ServerSocket(0);
             ServerConnection connection = new ServerConnection()) {
            CountDownLatch disconnected = new CountDownLatch(1);
            connection.setDisconnectListener(disconnected::countDown);
            connection.connect("localhost", server.getLocalPort());
            try (Socket peer = server.accept()) {
                connection.close();
                peer.setSoTimeout(2000);
                assertEquals(-1, peer.getInputStream().read());
                // 받기 스레드가 끝날 시간을 준 뒤에도 끊김 알림이 오지 않아야 한다.
                assertFalse(disconnected.await(500, TimeUnit.MILLISECONDS));
            }
        }
    }
}
