package chiikawa.server;

import chiikawa.common.protocol.Message;
import chiikawa.common.net.ReceiveDeadline;
import chiikawa.common.protocol.HeartbeatSettings;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageFormatException;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.UnknownCommandException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * 클라이언트 소켓 하나. 읽기 스레드는 받은 줄을 해석해 GameLoop 작업 큐에 넣고,
 * 쓰기 스레드는 보낼 큐에서 꺼내 소켓에 쓴다. 방 상태는 만지지 않는다.
 */
public final class ClientSession implements Connection {

    private sealed interface Outgoing {
        record Send(Message message) implements Outgoing {
        }

        record Close() implements Outgoing {
        }
    }

    private static final Pattern COMMAND_WORD = Pattern.compile("[A-Z][A-Z_]*");
    // 한 줄 최대 1024바이트를 넘는 줄은 글자 수로도 이 값을 넘기 전에 잘라서 메모리에 쌓지 않는다
    private static final int MAX_LINE_CHARS = Protocol.MAX_LINE_BYTES + 1;

    private final Socket socket;
    private final GameLoop gameLoop;
    private final Consumer<ClientSession> onClosed;
    private final Consumer<String> log;
    private final String name;
    private final MessageCodec codec = new MessageCodec();
    private final BlockingQueue<Outgoing> outbox = new LinkedBlockingQueue<>();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final HeartbeatSettings heartbeat;
    private ReceiveDeadline deadline;

    /**
     * @param onClosed 연결이 닫힐 때 한 번 불린다 (서버의 세션 목록에서 빼기)
     * @param log      한 줄씩 받을 로그 출력처
     */
    public ClientSession(Socket socket, GameLoop gameLoop, Consumer<ClientSession> onClosed,
                         Consumer<String> log) {
        this(socket, gameLoop, onClosed, log, HeartbeatSettings.DEFAULT);
    }

    public ClientSession(Socket socket, GameLoop gameLoop, Consumer<ClientSession> onClosed,
                         Consumer<String> log, HeartbeatSettings heartbeat) {
        this.socket = socket;
        this.gameLoop = gameLoop;
        this.onClosed = onClosed;
        this.log = log;
        this.name = String.valueOf(socket.getRemoteSocketAddress());
        this.heartbeat = heartbeat;
    }

    @Override
    public String describe() {
        return name;
    }

    public void start() throws IOException {
        socket.setTcpNoDelay(true);
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        log.accept("[접속] " + name);
        deadline = new ReceiveDeadline(heartbeat.timeoutMs(), this::close);
        deadline.start();
        startDaemon(() -> readLoop(reader), "session-reader " + name);
        startDaemon(() -> writeLoop(writer), "session-writer " + name);
    }

    @Override
    public void send(Message message) {
        if (!closed.get()) {
            outbox.add(new Outgoing.Send(message));
        }
    }

    @Override
    public void closeAfterFlush() {
        outbox.add(new Outgoing.Close());
    }

    /** 바로 닫는다(서버 종료 등). */
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        if (deadline != null) deadline.close();
        try {
            socket.close();
        } catch (IOException ignored) {
            // 이미 닫힌 소켓이어도 정리는 계속한다
        }
        outbox.clear();
        outbox.add(new Outgoing.Close()); // 쓰기 스레드를 깨워 끝낸다
        log.accept("[끊김] " + name);
        gameLoop.submitDisconnect(this);
        onClosed.accept(this);
    }

    private void readLoop(BufferedReader reader) {
        try {
            String line;
            while ((line = readBoundedLine(reader)) != null) {
                String received = line;
                deadline.received(() -> {
                    if (!closed.get()) handleLine(received);
                });
            }
        } catch (IOException e) {
            // 연결이 끊겼다. 아래에서 정리한다
        } finally {
            close();
        }
    }

    private void handleLine(String line) {
        if (line == TOO_LONG) {
            reject(Message.UNKNOWN_REQUEST, RejectCode.BAD_FORMAT);
            return;
        }
        try {
            Message message = codec.decode(line);
            if (message.type() == MessageType.PING) {
                send(Message.pong(message.fields().get(Message.TOKEN)));
            } else {
                gameLoop.submitMessage(this, message);
            }
        } catch (UnknownCommandException e) {
            reject(commandWord(line), RejectCode.UNKNOWN_COMMAND);
        } catch (MessageFormatException e) {
            reject(commandWord(line), RejectCode.BAD_FORMAT);
        }
    }

    private void reject(String request, RejectCode code) {
        log.accept("[거절] " + name + " " + request + " " + code);
        Message response = Message.reject(request, code);
        while (true) {
            try {
                codec.encode(response);
                break;
            } catch (MessageFormatException exception) {
                request = request.substring(0, request.length() - 1);
                response = Message.reject(request, code);
            }
        }
        send(response);
    }

    private void writeLoop(BufferedWriter writer) {
        try {
            while (true) {
                Outgoing next = outbox.take();
                switch (next) {
                    case Outgoing.Send send -> {
                        String encoded;
                        try {
                            encoded = codec.encode(send.message());
                        } catch (MessageFormatException exception) {
                            continue;
                        }
                        writer.write(encoded);
                        writer.write('\n');
                        // 큐에 더 있으면 모아서 한 번에 보낸다
                        if (outbox.isEmpty()) {
                            writer.flush();
                        }
                    }
                    case Outgoing.Close close -> {
                        writer.flush();
                        return;
                    }
                }
            }
        } catch (IOException | InterruptedException e) {
            // 보내기 실패도 연결 끊김으로 본다
        } finally {
            close();
        }
    }

    /** 받은 줄의 종류 단어. 읽을 수 없으면 UNKNOWN. */
    private static String commandWord(String line) {
        int space = line.indexOf(' ');
        String word = space < 0 ? line : line.substring(0, space);
        return COMMAND_WORD.matcher(word).matches() ? word : Message.UNKNOWN_REQUEST;
    }

    // 너무 긴 줄을 나타내는 표시. 내용 비교가 아니라 같은 객체인지로 구분한다
    private static final String TOO_LONG = new String("<too long>");

    /** 한 줄을 읽는다. 끝까지 읽었으면 null, 너무 길면 나머지를 버리고 TOO_LONG. */
    private static String readBoundedLine(BufferedReader reader) throws IOException {
        StringBuilder line = new StringBuilder();
        boolean tooLong = false;
        int value;
        while ((value = reader.read()) != -1) {
            if (value == '\n') {
                return tooLong ? TOO_LONG : line.toString();
            }
            if (!tooLong) {
                line.append((char) value);
                if (line.length() > MAX_LINE_CHARS) {
                    tooLong = true;
                    line.setLength(0);
                }
            }
        }
        return null; // 줄 끝 없이 끊긴 마지막 줄은 처리하지 않는다
    }

    private static void startDaemon(Runnable task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }
}
