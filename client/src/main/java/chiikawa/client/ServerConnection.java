package chiikawa.client;

import chiikawa.common.protocol.Message;
import chiikawa.common.net.ReceiveDeadline;
import chiikawa.common.protocol.HeartbeatSettings;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageFormatException;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.UnknownCommandException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.LinkedHashMap;
import java.util.OptionalLong;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongConsumer;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** 화면과 무관한 TCP 연결 하나. 리스너는 수신 스레드에서 호출된다. */
public final class ServerConnection implements AutoCloseable {
    private final MessageCodec codec = new MessageCodec();
    private final AtomicBoolean disconnectNotified = new AtomicBoolean();
    private final Object writeLock = new Object();
    private volatile Consumer<Message> messageListener = message -> {};
    private volatile Runnable disconnectListener = () -> {};
    private volatile Socket socket;
    private BufferedWriter writer;
    private Thread readerThread;
    private boolean closed;
    private final HeartbeatSettings heartbeat;
    private final Object latencyLock = new Object();
    private final LinkedHashMap<String, Long> pendingPings = new LinkedHashMap<>();
    private long nextToken;
    private long lastMeasuredToken = -1;
    private volatile long lastRttMs = -1;
    private volatile LongConsumer latencyListener = value -> {};
    private ReceiveDeadline deadline;
    private ScheduledExecutorService pingTimer;

    public ServerConnection() { this(HeartbeatSettings.DEFAULT); }

    public ServerConnection(HeartbeatSettings heartbeat) { this.heartbeat = Objects.requireNonNull(heartbeat); }

    public void setLatencyListener(LongConsumer listener) { latencyListener = Objects.requireNonNull(listener); }

    public OptionalLong lastRttMs() {
        long value = lastRttMs;
        return value < 0 ? OptionalLong.empty() : OptionalLong.of(value);
    }

    public void setMessageListener(Consumer<Message> listener) {
        messageListener = Objects.requireNonNull(listener);
    }

    public void setDisconnectListener(Runnable listener) {
        disconnectListener = Objects.requireNonNull(listener);
    }

    /** 재시도할 때는 새 연결 객체를 만든다. 연결 시도는 최대 2초 기다린다. */
    public synchronized void connect(String host, int port) throws IOException {
        if (closed || socket != null) {
            throw new IOException("이미 사용한 연결입니다");
        }
        Socket connected = new Socket();
        try {
            connected.connect(new InetSocketAddress(host, port), 2000);
            BufferedReader reader = new BufferedReader(new InputStreamReader(
                    connected.getInputStream(), StandardCharsets.UTF_8));
            writer = new BufferedWriter(new OutputStreamWriter(connected.getOutputStream(), StandardCharsets.UTF_8));
            socket = connected;
            deadline = new ReceiveDeadline(heartbeat.timeoutMs(), this::disconnect);
            pingTimer = Executors.newSingleThreadScheduledExecutor(task -> {
                var thread = new Thread(task, "client-ping");
                thread.setDaemon(true);
                return thread;
            });
            deadline.start();
            pingTimer.scheduleWithFixedDelay(this::ping, heartbeat.intervalMs(), heartbeat.intervalMs(), TimeUnit.MILLISECONDS);
            readerThread = new Thread(() -> receive(reader), "client-server-reader");
            readerThread.setDaemon(true);
            readerThread.start();
        } catch (IOException | RuntimeException exception) {
            connected.close();
            throw exception;
        }
    }

    public void send(Message message) throws IOException {
        String line = codec.encode(message);
        try {
            synchronized (writeLock) {
                Socket current = socket;
                if (current == null || current.isClosed()) {
                    throw new IOException("서버와 연결되어 있지 않습니다");
                }
                writer.write(line);
                writer.write('\n');
                writer.flush();
            }
        } catch (IOException exception) {
            disconnect();
            throw exception;
        }
    }

    private void receive(BufferedReader reader) {
        try {
            String line;
            while ((line = readBoundedLine(reader)) != null) {
                deadline.received();
                if (disconnectNotified.get()) break;
                Message message;
                try {
                    message = codec.decode(line);
                } catch (UnknownCommandException exception) {
                    // 서버가 나중에 추가한 종류는 건너뛴다. 클라이언트를 먼저 업데이트하지 않아도 끊기지 않는다.
                    continue;
                }
                if (message.type() == MessageType.PONG) pong(message);
                else messageListener.accept(message);
            }
        } catch (IOException exception) {
            // EOF나 통신 실패는 연결 종료로 화면에 알린다. 직접 닫은 경우에는 알리지 않는다.
        } catch (RuntimeException exception) {
            // 잘못된 서버 메시지나 화면 코드의 오류. 원인을 알 수 있게 남기고 연결을 끊는다.
            System.err.println("서버 메시지 처리 중 오류로 연결을 끊습니다: " + exception);
        } finally {
            disconnect();
        }
    }

    private void ping() {
        String token;
        synchronized (latencyLock) {
            if (disconnectNotified.get()) return;
            token = Long.toString(nextToken++);
            pendingPings.put(token, System.nanoTime());
            if (pendingPings.size() > 16) pendingPings.remove(pendingPings.keySet().iterator().next());
        }
        try { send(Message.ping(token)); }
        catch (IOException exception) { /* send가 기존 끊김 경로를 호출한다. */ }
    }

    private void pong(Message message) {
        long measured;
        synchronized (latencyLock) {
            String token = message.fields().get(Message.TOKEN);
            Long sent = pendingPings.remove(token);
            long number = Long.parseLong(token);
            if (sent == null || number <= lastMeasuredToken || disconnectNotified.get()) return;
            lastMeasuredToken = number;
            lastRttMs = Math.max(0, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - sent));
            measured = lastRttMs;
        }
        latencyListener.accept(measured);
    }

    /** 줄 끝이 오지 않는 잘못된 입력도 무제한으로 메모리에 쌓지 않는다. */
    private static String readBoundedLine(BufferedReader reader) throws IOException {
        StringBuilder line = new StringBuilder();
        int value;
        while ((value = reader.read()) != -1) {
            if (value == '\n') {
                return line.toString();
            }
            line.append((char) value);
            if (line.length() > Protocol.MAX_LINE_BYTES + 1) {
                throw new MessageFormatException("서버 메시지가 너무 깁니다");
            }
        }
        // 줄 끝 없이 끊긴 메시지는 적용하지 않는다.
        return null;
    }

    /** 직접 닫는다(예: leave). 끊김 리스너는 부르지 않는다. */
    @Override
    public void close() {
        disconnectNotified.set(true);
        closeSocket();
    }

    /** 서버 쪽 종료·통신 실패로 닫는다. 끊김 리스너는 처음 한 번만 부른다. */
    private void disconnect() {
        if (closeSocket() && disconnectNotified.compareAndSet(false, true)) {
            disconnectListener.run();
        }
    }

    /** 소켓을 닫는다. 연결된 적이 있으면 true. */
    private boolean closeSocket() {
        Socket current;
        synchronized (this) {
            closed = true;
            current = socket;
        }
        if (deadline != null) deadline.close();
        if (pingTimer != null) pingTimer.shutdownNow();
        if (current == null) {
            return false;
        }
        try {
            current.close();
        } catch (IOException ignored) {
            // 이미 닫힌 소켓이어도 종료 처리는 계속한다.
        }
        synchronized (latencyLock) {
            pendingPings.clear();
            lastRttMs = -1;
        }
        return true;
    }
}
