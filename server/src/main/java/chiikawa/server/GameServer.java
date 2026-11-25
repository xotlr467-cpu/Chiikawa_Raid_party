package chiikawa.server;

import chiikawa.common.protocol.HeartbeatSettings;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** 접속을 받아 세션을 만들고 게임 스레드를 돌린다. 포트 0이면 빈 포트를 쓴다(시험용). */
public final class GameServer {

    private final int requestedPort;
    private final Consumer<String> log;
    private final GameLoop gameLoop;
    private final HeartbeatSettings heartbeat;
    private final Set<ClientSession> sessions = ConcurrentHashMap.newKeySet();
    private ServerSocket serverSocket;
    private Thread acceptThread;

    /** 로그를 표준 출력에 쓴다. */
    public GameServer(int port) {
        this(port, System.out::println);
    }

    /** @param log 한 줄씩 받을 로그 출력처 (시험에서는 버리거나 모은다) */
    public GameServer(int port, Consumer<String> log) {
        this(port, log, HeartbeatSettings.DEFAULT);
    }

    public GameServer(int port, Consumer<String> log, HeartbeatSettings heartbeat) {
        this.requestedPort = port;
        this.log = log;
        this.gameLoop = new GameLoop(log);
        this.heartbeat = heartbeat;
    }

    public synchronized void start() throws IOException {
        if (serverSocket != null) {
            throw new IllegalStateException("이미 시작했습니다");
        }
        serverSocket = new ServerSocket(requestedPort);
        gameLoop.start();
        acceptThread = new Thread(this::acceptLoop, "accept");
        acceptThread.start();
    }

    /** 실제로 열린 포트. */
    public synchronized int getPort() {
        if (serverSocket == null) {
            throw new IllegalStateException("아직 시작하지 않았습니다");
        }
        return serverSocket.getLocalPort();
    }

    /** 새 접속을 그만 받고, 모든 연결을 닫은 뒤 게임 스레드를 끝낸다. */
    public synchronized void stop() throws InterruptedException {
        if (serverSocket == null) {
            return;
        }
        try {
            serverSocket.close();
        } catch (IOException ignored) {
            // 닫는 중 오류는 무시하고 정리를 계속한다
        }
        acceptThread.join();
        for (ClientSession session : List.copyOf(sessions)) {
            session.close();
        }
        gameLoop.stop();
        serverSocket = null;
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket socket = serverSocket.accept();
                ClientSession session = new ClientSession(socket, gameLoop, sessions::remove, log, heartbeat);
                sessions.add(session);
                try {
                    session.start();
                } catch (IOException e) {
                    session.close();
                }
            } catch (IOException e) {
                // serverSocket이 닫히면 accept가 실패하고 반복이 끝난다
            }
        }
    }
}
