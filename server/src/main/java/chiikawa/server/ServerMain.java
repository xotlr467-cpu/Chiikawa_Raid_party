package chiikawa.server;

import chiikawa.common.protocol.Protocol;
import java.io.IOException;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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
        printAddresses(server.getPort());
    }

    private static void printAddresses(int port) {
        List<ServerAddressText.Device> devices = new ArrayList<>();
        boolean lookupFailed = false;
        try {
            var interfaces = NetworkInterface.getNetworkInterfaces();
            if (interfaces != null) {
                for (NetworkInterface device : Collections.list(interfaces)) {
                    devices.add(new ServerAddressText.Device(device.getName(), device.getDisplayName(),
                            device.isUp(), device.isLoopback(), device.isVirtual(),
                            Collections.list(device.getInetAddresses())));
                }
            }
        } catch (SocketException | SecurityException exception) {
            lookupFailed = true;
            devices.clear();
        }
        ServerAddressText.lines(devices, port, lookupFailed).forEach(System.out::println);
    }
}
