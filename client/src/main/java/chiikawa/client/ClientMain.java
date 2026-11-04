package chiikawa.client;

import chiikawa.client.console.ConsoleClient;
import chiikawa.common.protocol.Protocol;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.Reader;
import java.nio.charset.Charset;

/** 확인용 콘솔 실행 진입점. 인자: 주소(기본 localhost), 포트(기본 5000). */
public final class ClientMain {
    private ClientMain() {}

    public static void main(String[] args) {
        try {
            // 키보드와 화면은 터미널의 글자 방식을 따른다. 서버와의 통신은 이와 상관없이 UTF-8이다.
            Charset terminal = System.out.charset();
            run(args, new InputStreamReader(System.in, terminal), new PrintWriter(System.out, true, terminal));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    static void run(String[] args, Reader input, PrintWriter output) throws InterruptedException {
        int port = Protocol.DEFAULT_PORT;
        try {
            if (args.length > 2) { throw new IllegalArgumentException(); }
            if (args.length > 1) { port = Integer.parseInt(args[1]); }
            if (port < 1 || port > 65535) { throw new IllegalArgumentException(); }
        } catch (IllegalArgumentException exception) {
            output.println("사용법: ClientMain [주소] [포트: 1~65535]");
            return;
        }
        new ConsoleClient(input, output).run(args.length > 0 ? args[0] : "localhost", port);
    }
}
