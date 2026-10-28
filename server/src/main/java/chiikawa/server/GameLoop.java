package chiikawa.server;

import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RejectCode;
import chiikawa.server.room.Room;
import chiikawa.server.room.RoomResult;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * 게임 스레드. 작업 큐에서 하나씩 꺼내 방(Room)에 맡기고, 결과를 연결들에 나눠 보낸다.
 * 방 상태와 입장 목록은 이 스레드만 만지므로 락이 필요 없다 (research.md 4번).
 * 같은 캐릭터를 거의 동시에 요청하면 큐에 먼저 들어온 요청이 이긴다.
 */
public final class GameLoop {

    private sealed interface Task {
        record Received(Connection connection, Message message) implements Task {
        }

        record Disconnected(Connection connection) implements Task {
        }

        record Stop() implements Task {
        }
    }

    private final BlockingQueue<Task> tasks = new LinkedBlockingQueue<>();
    private final Room room = new Room();
    // 입장한 연결 → 닉네임. 넣은 순서와 관계없이 연결 객체 자체로 구분한다.
    private final Map<Connection, String> joined = new IdentityHashMap<>();
    private Thread thread;

    // ---- 다른 스레드(읽기 스레드)에서 부르는 메서드 ----

    /** 받은 메시지를 작업 큐에 넣는다. */
    public void submitMessage(Connection connection, Message message) {
        tasks.add(new Task.Received(connection, message));
    }

    /** 연결 끊김을 작업 큐에 넣는다. */
    public void submitDisconnect(Connection connection) {
        tasks.add(new Task.Disconnected(connection));
    }

    public synchronized void start() {
        if (thread != null) {
            throw new IllegalStateException("이미 시작했습니다");
        }
        thread = new Thread(this::run, "game-loop");
        thread.start();
    }

    /** 지금까지 들어온 작업을 처리한 뒤 게임 스레드를 끝낸다. */
    public synchronized void stop() throws InterruptedException {
        if (thread == null) {
            return;
        }
        tasks.add(new Task.Stop());
        thread.join();
        thread = null;
    }

    private void run() {
        try {
            while (true) {
                Task task = tasks.take();
                switch (task) {
                    case Task.Received received -> handleMessage(received.connection(), received.message());
                    case Task.Disconnected disconnected -> handleDisconnect(disconnected.connection());
                    case Task.Stop stop -> {
                        return;
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- 게임 스레드에서만 부르는 메서드 (시험에서는 직접 부른다) ----

    void handleMessage(Connection connection, Message message) {
        String nickname = joined.get(connection);
        MessageType type = message.type();
        switch (type) {
            case HELLO -> handleHello(connection, message);
            case SELECT -> apply(connection, type,
                    room.select(nickname, message.field(Message.CHARACTER).orElse(null)));
            case READY -> apply(connection, type, room.ready(nickname));
            case UNREADY -> apply(connection, type, room.unready(nickname));
            case LEAVE -> {
                removeAndLeave(connection);
                connection.closeAfterFlush();
            }
            case WELCOME, ROOM_STATE, GAME_START, REJECT ->
                    connection.send(Message.reject(type, RejectCode.UNKNOWN_COMMAND));
        }
    }

    void handleDisconnect(Connection connection) {
        removeAndLeave(connection);
    }

    private void handleHello(Connection connection, Message message) {
        RoomResult result = room.join(
                joined.containsKey(connection),
                message.field(Message.VERSION).orElse(null),
                message.field(Message.NICKNAME).orElse(null));
        if (result instanceof RoomResult.Accepted accepted) {
            // 입장이 성공하면 WELCOME에 정리된 닉네임이 담겨 있다
            String nickname = accepted.toRequester().get(0).field(Message.NICKNAME).orElseThrow();
            joined.put(connection, nickname);
        }
        apply(connection, MessageType.HELLO, result);
    }

    /** 입장한 연결이면 목록에서 빼고 방에서 나가게 한 뒤 남은 사람들에게 알린다. 여러 번 불려도 한 번만 처리한다. */
    private void removeAndLeave(Connection connection) {
        String nickname = joined.remove(connection);
        if (nickname == null) {
            return;
        }
        apply(connection, MessageType.LEAVE, room.leave(nickname));
    }

    private void apply(Connection requester, MessageType request, RoomResult result) {
        switch (result) {
            case RoomResult.Rejected rejected -> {
                requester.send(Message.reject(request, rejected.code()));
                if (rejected.closeConnection()) {
                    requester.closeAfterFlush();
                }
            }
            case RoomResult.Accepted accepted -> {
                accepted.toRequester().forEach(requester::send);
                broadcast(accepted.toAll());
            }
        }
    }

    private void broadcast(List<Message> messages) {
        for (Message message : messages) {
            for (Connection connection : joined.keySet()) {
                connection.send(message);
            }
        }
    }
}
