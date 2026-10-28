package chiikawa.server;

import chiikawa.common.protocol.Protocol;
import java.io.IOException;

/** 서버 실행 진입점. 인자: [포트] (없으면 5000). */
public final class ServerMain {

    private ServerMain() {
    }

    public static void main(String[] args) throws IOException {
        int port = Protocol.DEFAULT_PORT;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("포트는 숫자여야 합니다: " + args[0]);
                System.exit(1);
            }
        }

        GameServer server = new GameServer(port);
        server.start();
        System.out.println("서버 시작: 포트 " + server.getPort());

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                server.stop();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            System.out.println("서버 종료");
        }));
    }
}
