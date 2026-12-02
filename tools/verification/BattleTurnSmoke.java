import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** LobbySmoke.App을 이용해 별도 JVM의 실제 콘솔 턴 진행을 확인한다. */
public class BattleTurnSmoke extends LobbySmoke {
    private static void state(List<App> clients, int round, String turn) throws Exception {
        for (App app : clients) {
            app.await("라운드 " + round + " | 차례: " + turn + " (");
            app.await("명령 안내:");
        }
    }
    private static void awaitTimeout(App app, long deadline) throws Exception {
        while (System.nanoTime() < deadline) {
            String line = app.lines.poll(Math.max(1, deadline-System.nanoTime()), TimeUnit.NANOSECONDS);
            if (line != null && line.contains("p1: 시간 초과")) { return; }
        }
        throw new AssertionError("시간 초과 기록 없음: " + app.name);
    }
    public static void main(String[] args) throws Exception {
        try {
            for (int count = 1; count <= 3; count++) {
                App server = new App("server-"+count, "chiikawa.server.ServerMain", "0");
                String started = server.await("서버 시작: 포트 ");
                int port = Integer.parseInt(started.substring(started.lastIndexOf(' ')+1));
                List<App> clients = new ArrayList<>();
                String[] characters = {"usagi", "chiikawa", "hachiware"};
                for (int i=0; i<count; i++) {
                    clients.add(client("p"+(i+1), port));
                    for (App app:clients) { app.lobby(); }
                }
                for (int i=0; i<count; i++) {
                    clients.get(i).send("select " + characters[i]);
                    for (App app:clients) { app.lobby(); }
                }
                for (int i=0; i<count; i++) {
                    clients.get(i).send("ready");
                    if (i<count-1) { for (App app:clients) { app.lobby(); } }
                }
                leaderStart(clients.getFirst()); // 012: 모두 준비한 뒤 방장이 확인하고 시작한다.
                state(clients,1,"p1");
                if (count>1) {
                    clients.get(1).send("end");
                    clients.get(1).await("지금은 내 차례가 아닙니다");
                    for (App app:clients) { app.send("status"); }
                    state(clients,1,"p1");
                }
                for (int i=0; i<count; i++) {
                    clients.get(i).send("end");
                    if (i<count-1) { state(clients,1,"p"+(i+2)); }
                    else { state(clients,2,"p1"); }
                }
                pass(count+" clients: start, status, ordered turns and round 2" + (count>1?", out-of-turn rejection":""));
                if (count==2) {
                    long began=System.nanoTime();
                    long deadline=began+TimeUnit.SECONDS.toNanos(61);
                    System.out.println("WAIT real 60-second turn timeout (two clients)");
                    TimeUnit.MILLISECONDS.sleep(1200);
                    List<Integer> counters=new ArrayList<>();
                    for(App app:clients) { app.send("status"); }
                    for(App app:clients) {
                        String heading=app.await("라운드 2 | 차례: p1 (");
                        var matcher=java.util.regex.Pattern.compile(".*남은 시간 ([0-9]+)초.*").matcher(heading);
                        if(!matcher.matches()) { throw new AssertionError(heading); }
                        int seconds=Integer.parseInt(matcher.group(1));
                        if(seconds>=60 || seconds<=0) { throw new AssertionError("시간 표시가 줄지 않음: "+heading); }
                        counters.add(seconds); app.await("명령 안내:");
                    }
                    if(Math.abs(counters.get(0)-counters.get(1))>1) { throw new AssertionError("두 화면 시간 불일치: "+counters); }
                    System.out.println("PASS countdown status seconds="+counters);
                    for (App app:clients) { awaitTimeout(app,deadline); }
                    state(clients,2,"p2");
                    long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-began);
                    if (elapsed>61000) { throw new AssertionError("시간 초과 전환 지연 " + elapsed); }
                    pass("real timeout: both consoles show TIMEOUT p1 and p2 turn after " + elapsed + "ms");
                }
                for (App app:clients) { app.send("leave"); app.exits(); }
                server.stop();
            }
        } finally {
            StringBuilder transcript=new StringBuilder();
            for (App app:apps) {
                app.close();
                transcript.append("=== ").append(app.name).append(" ===\n");
                synchronized(app.transcript) {
                    for(String line:app.transcript) { transcript.append(line).append('\n'); }
                }
            }
            Files.writeString(Path.of("build/battle-turn-smoke-transcript.txt"),transcript,StandardCharsets.UTF_8);
        }
    }
}
