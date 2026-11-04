import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** 실제 실행 진입점을 별도 JVM으로 띄워 콘솔 입출력을 검증한다. */
public class LobbySmoke {
    static final List<App> apps = new ArrayList<>();
    static final List<String> results = new ArrayList<>();
    static final String cp = String.join(File.pathSeparator,
        "common/build/classes/java/main", "server/build/classes/java/main", "client/build/classes/java/main");
    static class App implements AutoCloseable {
        final Process process;
        final PrintWriter input;
        final BlockingQueue<String> lines = new LinkedBlockingQueue<>();
        final List<String> transcript = Collections.synchronizedList(new ArrayList<>());
        final String name;
        App(String name, String main, String... args) throws Exception {
            this.name = name;
            List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java.exe").toString(),
                "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-cp", cp, main));
            command.addAll(List.of(args));
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            input = new PrintWriter(process.getOutputStream(), true, StandardCharsets.UTF_8);
            Thread reader = new Thread(() -> {
                try (var stream = process.inputReader(StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = stream.readLine()) != null) { transcript.add(line); lines.add(line); }
                } catch (IOException ignored) {}
            });
            reader.setDaemon(true); reader.start(); apps.add(this);
        }
        void send(String text) { input.println(text); }
        String await(String text) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (System.nanoTime() < deadline) {
                String line = lines.poll(Math.max(1, deadline-System.nanoTime()), TimeUnit.NANOSECONDS);
                if (line != null && line.contains(text)) return line;
            }
            throw new AssertionError(name + " missing " + text + " : " + transcript);
        }
        void lobby() throws Exception { await("명령 안내:"); }
        void exits() throws Exception {
            if (!process.waitFor(2, TimeUnit.SECONDS)) throw new AssertionError(name + " did not exit");
        }
        void stop() throws Exception { process.destroyForcibly(); exits(); }
        public void close() { if (process.isAlive()) { process.destroyForcibly(); } }
    }
    static App client(String name, int port) throws Exception {
        App app = new App(name, "chiikawa.client.ClientMain", "localhost", ""+port);
        app.await("닉네임을 입력"); app.send(name); return app;
    }
    static void allLobby(App... peers) throws Exception { for (App p : peers) p.lobby(); }
    static void started(App... peers) throws Exception {
        for (App p : peers) { p.await("게임 시작!"); p.await("라운드 1 | 차례:"); p.await("명령 안내:"); }
    }
    static void pass(String result) { results.add(result); System.out.println("PASS " + result); }
    public static void main(String[] ignored) throws Exception {
        try {
            App server = new App("server", "chiikawa.server.ServerMain", "0");
            String start = server.await("서버 시작: 포트 ");
            int port = Integer.parseInt(start.substring(start.lastIndexOf(' ')+1));
            App a=client("ts",port); a.lobby();
            App b=client("jy",port); allLobby(a,b);
            b.send("ready"); b.await("캐릭터를 먼저 선택하세요");
            a.send("select usagi"); allLobby(a,b);
            b.send("select usagi"); b.await("이미 선택된 캐릭터입니다");
            App duplicate=client("ts",port); duplicate.await("이미 사용 중인 닉네임입니다");
            duplicate.await("닉네임을 입력"); duplicate.send("guest");
            allLobby(a,b,duplicate); App c=duplicate;
            for (App p : List.of(a,b,c)) {
                if (p.transcript.stream().noneMatch(s -> s.contains("참가자 목록 (3/3)")))
                    throw new AssertionError("3-player roster missing");
            }
            App fourth=client("extra",port); fourth.await("방이 가득 찼습니다"); fourth.exits();
            long before=System.nanoTime();
            b.send("select chiikawa"); allLobby(a,b,c);
            c.send("select hachiware"); allLobby(a,b,c);
            long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-before);
            if (elapsed >= 1000) throw new AssertionError("selection sync took " + elapsed + "ms");
            a.send("ready"); allLobby(a,b,c);
            a.send("select chiikawa"); a.await("준비를 취소한 뒤 캐릭터를 바꿀 수 있습니다");
            b.send("ready"); allLobby(a,b,c);
            for (App p:List.of(a,b,c)) if (p.transcript.stream().anyMatch(s->s.contains("게임 시작!")))
                throw new AssertionError("premature start");
            c.send("ready"); started(a,b,c);
            for (App p:List.of(a,b,c)) {
                for (String expected:List.of("P1 ts - 우사기", "P2 jy - 치이카와", "P3 guest - 하치와레"))
                    if (p.transcript.stream().noneMatch(s->s.contains(expected))) throw new AssertionError(expected);
            }
            pass("A: three console clients, selection sync " + elapsed + "ms, unanimous ready and identical start roster");
            App late=client("late",port); late.await("게임이 진행 중입니다"); late.exits();
            pass("B: duplicate character, no character ready, ready selection, full room, nickname retry, late join");
            c.send("leave"); c.exits(); b.send("leave"); b.exits(); a.send("leave"); a.exits();
            // 새 접속이 성공해야 이전 방이 실제로 비워졌음을 알 수 있다.
            App survivor=client("survivor",port); survivor.lobby();
            App leaving=client("leaving",port); allLobby(survivor,leaving);
            leaving.send("select usagi"); allLobby(survivor,leaving);
            leaving.stop(); survivor.lobby();
            survivor.send("select usagi"); survivor.await("우사기 (공격 · 연타) - survivor 선택"); survivor.lobby();
            App unready=client("unready",port); allLobby(survivor,unready);
            survivor.send("ready"); allLobby(survivor,unready);
            unready.send("leave"); unready.exits(); started(survivor);
            server.stop(); survivor.await("서버와 연결이 끊겼습니다"); survivor.exits();
            App offline=new App("offline", "chiikawa.client.ClientMain", "localhost", ""+port);
            offline.await("서버에 연결할 수 없습니다"); offline.send("n"); offline.exits();
            pass("C: forced client exit releases character, unready leave starts survivor, server exit and offline connection");
            App soloServer=new App("solo-server", "chiikawa.server.ServerMain", "0");
            String soloStart=soloServer.await("서버 시작: 포트 ");
            int soloPort=Integer.parseInt(soloStart.substring(soloStart.lastIndexOf(' ')+1));
            App solo=client("solo",soloPort); solo.lobby();
            solo.send("select chiikawa"); solo.lobby(); solo.send("ready"); started(solo);
            solo.send("leave"); solo.exits(); soloServer.stop();
            pass("D: solo chiikawa selection and immediate start");
        } finally {
            for (App app:apps) app.close();
            StringBuilder log=new StringBuilder();
            for (App app:apps) { log.append("=== ").append(app.name).append(" ===\n");
                synchronized(app.transcript) { for(String line:app.transcript) log.append(line).append('\n'); } }
            Files.writeString(Path.of("build/lobby-smoke-transcript.txt"),log,StandardCharsets.UTF_8);
        }
    }
}
