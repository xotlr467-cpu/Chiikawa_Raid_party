package chiikawa.client.window;

import chiikawa.client.ServerConnection;
import chiikawa.common.protocol.Message;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import javafx.application.Platform;

/**
 * 창과 ServerConnection 사이의 다리 (research 5번).
 * 연결과 보내기는 보내기 전용 스레드 하나에서 하고, 받은 메시지와 끊김은 Platform.runLater로 화면 스레드에 넘긴다.
 * 닫았거나 새로 접속한 뒤에 옛 연결에서 늦게 도착한 메시지는 버린다.
 */
final class ConnectionOutbox implements Outbox {
    private final ExecutorService sender = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "client-sender");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicReference<ServerConnection> active = new AtomicReference<>();
    private final Consumer<Message> onMessage;
    private final Runnable onDisconnect;
    private final BiConsumer<String, Integer> onConnectFailed;
    private final LongConsumer onLatency;

    /** 세 알림 모두 화면 스레드에서 불린다. */
    ConnectionOutbox(Consumer<Message> onMessage, Runnable onDisconnect, BiConsumer<String, Integer> onConnectFailed) {
        this(onMessage, onDisconnect, onConnectFailed, value -> {});
    }

    ConnectionOutbox(Consumer<Message> onMessage, Runnable onDisconnect,
                     BiConsumer<String, Integer> onConnectFailed, LongConsumer onLatency) {
        this.onMessage = Objects.requireNonNull(onMessage);
        this.onDisconnect = Objects.requireNonNull(onDisconnect);
        this.onConnectFailed = Objects.requireNonNull(onConnectFailed);
        this.onLatency = Objects.requireNonNull(onLatency);
    }

    @Override
    public void connect(String host, int port, Message first) {
        ServerConnection previous = active.getAndSet(null);
        sender.execute(() -> {
            if (previous != null) {
                previous.close();
            }
            ServerConnection connection = new ServerConnection();
            connection.setLatencyListener(value -> Platform.runLater(() -> {
                if (active.get() == connection) onLatency.accept(value);
            }));
            connection.setMessageListener(message -> Platform.runLater(() -> {
                if (active.get() == connection) {
                    onMessage.accept(message);
                }
            }));
            connection.setDisconnectListener(() -> Platform.runLater(() -> {
                if (active.compareAndSet(connection, null)) {
                    onDisconnect.run();
                }
            }));
            try {
                connection.connect(host, port);
                active.set(connection);
                connection.send(first);
            } catch (IOException | RuntimeException exception) {
                active.compareAndSet(connection, null);
                connection.close();
                Platform.runLater(() -> onConnectFailed.accept(host, port));
            }
        });
    }

    @Override
    public void send(Message message) {
        ServerConnection connection = active.get();
        if (connection == null) {
            return;
        }
        sender.execute(() -> {
            try {
                connection.send(message);
            } catch (RuntimeException exception) {
                active.compareAndSet(connection, null);
                connection.close();
                Platform.runLater(onDisconnect);
            } catch (IOException ignored) {
                // ServerConnection이 연결을 닫고 끊김 알림을 보낸다.
            }
        });
    }

    @Override
    public void close() {
        ServerConnection connection = active.getAndSet(null);
        if (connection != null) {
            sender.execute(connection::close);
        }
    }

    /** 창을 닫을 때: 접속 중이면 LEAVE를 보내고 닫는다. 보내기 스레드가 일을 마칠 때까지 잠깐 기다린다(FR-019). */
    void shutdown() {
        ServerConnection connection = active.getAndSet(null);
        if (connection != null) {
            sender.execute(() -> {
                try {
                    connection.send(Message.leave());
                } catch (IOException ignored) {
                    // 이미 끊긴 연결이면 보낼 필요가 없다.
                }
                connection.close();
            });
        }
        sender.shutdown();
        try {
            sender.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
