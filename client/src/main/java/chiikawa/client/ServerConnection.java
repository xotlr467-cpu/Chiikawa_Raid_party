package chiikawa.client;

import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageFormatException;
import chiikawa.common.protocol.Protocol;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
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
            close();
            throw exception;
        }
    }

    private void receive(BufferedReader reader) {
        try {
            String line;
            while ((line = readBoundedLine(reader)) != null) {
                messageListener.accept(codec.decode(line));
            }
        } catch (IOException | RuntimeException exception) {
            // EOF, 통신 실패, 잘못된 서버 메시지는 모두 연결 종료로 화면에 알린다.
        } finally {
            close();
        }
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

    @Override
    public void close() {
        Socket current;
        synchronized (this) {
            closed = true;
            current = socket;
        }
        if (current == null) {
            return;
        }
        try {
            current.close();
        } catch (IOException ignored) {
            // 연결 종료 시에도 알림은 반드시 한 번 전달한다.
        }
        if (disconnectNotified.compareAndSet(false, true)) {
            disconnectListener.run();
        }
    }
}
