import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

/** 실제 서버·콘솔 JVM으로 승리, 패배, 3인 중 한 명의 강제 종료를 확인한다. */
public class BattleResultSmoke extends BattleCardSmoke {
    record Frame(int round, String turn, boolean ended, int hp, int energy, int handSize,
                 int monsterHp, List<String> rows, String help) {}

    static Frame frame(App app, String name) throws Exception {
        String heading=app.await("라운드 ");
        int round=Integer.parseInt(heading.split(" ")[1]);
        boolean ended=heading.contains("전투 종료");
        Matcher turnMatch=Pattern.compile(".*차례: (\\S+) .*?").matcher(heading);
        String turn=ended?"":turnMatch.matches()?turnMatch.group(1):"";
        String monster=app.await("큰괴물 HP ");
        if(!monster.contains("다음 행동:")) { throw new AssertionError("몬스터 예고 없음: "+monster); }
        int monsterHp=Integer.parseInt(monster.substring("큰괴물 HP ".length(),monster.indexOf('/')));
        List<String> rows=new ArrayList<>(); String help=null; int hp=-1,energy=-1,size=-1;
        for(int i=0;i<5;i++) {
            String line=app.lines.poll(2,TimeUnit.SECONDS);
            if(line==null) { throw new AssertionError("불완전한 전투 화면"); }
            if(line.startsWith("명령 안내:")) { help=line; break; }
            rows.add(line);
            Matcher own=Pattern.compile("P[1-3] "+Pattern.quote(name)+" \\[.*?\\] HP ([0-9]+)/.*? 기력 ([0-9]+) 손패 ([0-9]+).*").matcher(line);
            if(own.matches()) { hp=Integer.parseInt(own.group(1)); energy=Integer.parseInt(own.group(2)); size=Integer.parseInt(own.group(3)); }
        }
        if(help==null || hp<0) { throw new AssertionError("전투 화면 항목 누락: "+rows); }
        if(ended && (!help.contains("leave") || help.contains("play") || help.contains("end"))) {
            throw new AssertionError("종료 뒤 잘못된 안내: "+help);
        }
        return new Frame(round,turn,ended,hp,energy,size,monsterHp,List.copyOf(rows),help);
    }
    static Frame outcome(App app,String name,String expected) throws Exception {
        app.await(expected); Frame result=frame(app,name);
        if(!result.ended()) { throw new AssertionError("최종 화면이 아님"); }
        return result;
    }
    static void solo(boolean attack) throws Exception {
        String name=attack?"winner":"defender";
        App server=server(name+"-server");
        App app=client(name,port(server)); app.lobby();
        app.send("select usagi"); app.lobby(); app.send("ready"); leaderStart(app);
        Frame current=frame(app,name);
        for(int step=0;step<150 && !current.ended();step++) {
            Optional<Card> playable=Optional.empty();
            if(attack) {
                app.send("hand"); List<Card> cards=hand(app,current.handSize());
                int hp=current.hp();
                playable=cards.stream().filter(card->card.name().equals("우라!") && hp>2).findFirst();
                if(playable.isEmpty()) {
                    int energy=current.energy();
                    playable=cards.stream().filter(card->card.cost()<=energy &&
                            List.of("연타","할퀴기","난타").contains(card.name())).findFirst();
                }
            }
            app.send(playable.isPresent()?"play "+playable.orElseThrow().id():"end");
            current=frame(app,name);
        }
        if(!current.ended()) { throw new AssertionError("전투가 끝나지 않음"); }
        Frame last=outcome(app,name,attack?"승리!":"패배…");
        if(attack?last.monsterHp()!=0:last.hp()!=0) { throw new AssertionError("잘못된 최종 HP"); }
        if(!attack && (app.transcript.stream().noneMatch(line->line.contains("큰괴물: 주먹질 → "+name+" 피해 8"))
                || app.transcript.stream().noneMatch(line->line.contains("다음 행동: 휘두르기 (모두에게 피해 5)")))) {
            throw new AssertionError("몬스터 첫 피해 8 또는 다음 행동 예고가 확인되지 않음");
        }
        app.send("end"); app.await("전투가 끝났습니다. leave로 나갈 수 있습니다");
        app.send("play c1"); app.await("전투가 끝났습니다. leave로 나갈 수 있습니다");
        pass(name+": outcome and final HP, leave-only help, post-battle command guidance (round "+last.round()+")");
        app.send("leave"); app.exits(); server.stop();
    }
    static void disconnect() throws Exception {
        App server=server("disconnect-server"); int port=port(server);
        List<App> clients=new ArrayList<>(); String[] characters={"usagi","chiikawa","hachiware"};
        for(int i=0;i<3;i++) {
            clients.add(client("p"+(i+1),port)); for(App app:clients) { app.lobby(); }
        }
        for(int i=0;i<3;i++) {
            clients.get(i).send("select "+characters[i]); for(App app:clients) { app.lobby(); }
        }
        for(int i=0;i<3;i++) {
            clients.get(i).send("ready"); if(i<2) { for(App app:clients) { app.lobby(); } }
        }
        leaderStart(clients.getFirst()); // 012: 모두 준비한 뒤 방장이 확인하고 시작한다.
        for(App app:clients) { frame(app,app.name); }
        clients.getFirst().send("end");
        for(App app:clients) {
            if(!frame(app,app.name).turn().equals("p2")) { throw new AssertionError("P2 차례가 아님"); }
        }
        clients.get(1).stop();
        List<App> survivors=List.of(clients.getFirst(),clients.get(2));
        Frame current=null;
        for(App app:survivors) {
            current=frame(app,app.name);
            if(!current.turn().equals("p3") || current.rows().stream().noneMatch(row->row.contains("P2 p2") && row.contains("연결 끊김(쓰러짐)"))) {
                throw new AssertionError("연결 끊김 표시/차례 오류");
            }
        }
        for(int step=0;step<100 && !current.ended();step++) {
            String turn=current.turn();
            App active=survivors.stream().filter(app->app.name.equals(turn)).findFirst().orElseThrow();
            active.send("end");
            Frame previous=null;
            for(App app:survivors) {
                current=frame(app,app.name);
                if(previous!=null && (!previous.turn().equals(current.turn()) || !previous.rows().equals(current.rows()))) {
                    throw new AssertionError("남은 두 화면 불일치");
                }
                previous=current;
            }
        }
        if(!current.ended()) { throw new AssertionError("연결 끊김 뒤 전투 미종료"); }
        for(App app:survivors) { outcome(app,app.name,"패배…"); app.send("leave"); app.exits(); }
        pass("3 clients: kill P2 on own turn, both show LEFT/P3, skip P2 and finish with matching final state");
        server.stop();
    }
    public static void main(String[] args) throws Exception {
        try { solo(true); solo(false); disconnect(); }
        finally {
            StringBuilder transcript=new StringBuilder();
            for(App app:apps) {
                app.close(); transcript.append("=== ").append(app.name).append(" ===\n");
                synchronized(app.transcript) { for(String line:app.transcript) { transcript.append(line).append('\n'); } }
            }
            Files.writeString(Path.of("build/battle-result-smoke-transcript.txt"),transcript,StandardCharsets.UTF_8);
        }
    }
}
