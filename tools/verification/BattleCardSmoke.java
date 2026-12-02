import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** 별도 서버/콘솔 JVM으로 카드 quickstart의 A 1~3, B 4, C 1~3을 확인한다. */
public class BattleCardSmoke extends LobbySmoke {
    record Card(String id, String name, int cost) {}
    record Screen(int energy, int handSize, int shield, int monsterHp, List<Card> hand) {}

    static List<Card> hand(App app, int count) throws Exception {
        app.await("내 손패:");
        List<Card> cards = new ArrayList<>();
        for (int i=0; i<count; i++) {
            String line=app.await("(기력 ");
            Matcher match=Pattern.compile("(c[0-9]+) (.+) \\(기력 ([0-9]+)\\) - .+").matcher(line);
            if (!match.matches()) { throw new AssertionError(line); }
            cards.add(new Card(match.group(1),match.group(2),Integer.parseInt(match.group(3))));
        }
        return cards;
    }
    static Screen screen(App app, int round, String turn, int index, String name, boolean autoHand) throws Exception {
        app.await("라운드 "+round+" | 차례: "+turn+" (");
        String monster=app.await("큰괴물 HP ");
        String player=app.await("P"+index+" "+name+" [");
        Matcher stats=Pattern.compile(".* 보호막 ([0-9]+) 기력 ([0-9]+) 손패 ([0-9]+)").matcher(player);
        Matcher hp=Pattern.compile("큰괴물 HP ([0-9]+)/.*").matcher(monster);
        if (!stats.matches() || !hp.matches()) { throw new AssertionError(player); }
        int count=Integer.parseInt(stats.group(3));
        app.await("명령 안내:");
        return new Screen(Integer.parseInt(stats.group(2)), count,Integer.parseInt(stats.group(1)),
                Integer.parseInt(hp.group(1)),autoHand?hand(app,count):List.of());
    }
    static App server(String name) throws Exception { return new App(name,"chiikawa.server.ServerMain","0"); }
    static int port(App app) throws Exception {
        String started=app.await("서버 시작: 포트 ");
        return Integer.parseInt(started.substring(started.lastIndexOf(' ')+1));
    }
    static String play(Card card, String target) {
        return "play "+card.id()+(card.name().equals("막기")||card.name().equals("호호")?" "+target:"");
    }
    public static void main(String[] args) throws Exception {
        try {
            App soloServer=server("solo-server");
            App solo=client("solo",port(soloServer)); solo.lobby();
            solo.send("select usagi"); solo.lobby(); solo.send("ready"); leaderStart(solo);
            int round=1;
            Screen current=screen(solo,round,"solo",1,"solo",true);
            if (current.hand().stream().noneMatch(card->card.name().equals("연타"))) {
                solo.send("end"); round++;
                current=screen(solo,round,"solo",1,"solo",true);
            }
            Card combo=current.hand().stream().filter(card->card.name().equals("연타")).findFirst().orElseThrow();
            int beforeHp=current.monsterHp();
            solo.send(play(combo,"solo")); solo.await("solo: 연타 → 큰괴물 피해 3, 3");
            current=screen(solo,round,"solo",1,"solo",false);
            if (current.energy()!=2 || current.handSize()!=4 || current.monsterHp()!=beforeHp-6) {
                throw new AssertionError("연타 결과: "+current);
            }
            solo.send("hand");
            if (hand(solo,4).stream().anyMatch(card->card.id().equals(combo.id()))) { throw new AssertionError("사용 카드가 남음"); }
            solo.send(play(combo,"solo")); solo.await("손패에 없는 카드입니다");
            pass("solo: automatic hand, COMBO 3+3, energy 3->2, reduced hand, used card rejection");
            solo.send("leave"); solo.exits(); soloServer.stop();

            App pairServer=server("pair-server"); int pairPort=port(pairServer);
            App first=client("p1",pairPort); first.lobby();
            App second=client("p2",pairPort); first.lobby(); second.lobby();
            first.send("select usagi"); first.lobby(); second.lobby();
            second.send("select chiikawa"); first.lobby(); second.lobby();
            first.send("ready"); first.lobby(); second.lobby(); second.send("ready"); leaderStart(first);
            screen(first,1,"p1",1,"p1",true); screen(second,1,"p1",2,"p2",false);
            first.send("end");
            screen(first,1,"p2",1,"p1",false);
            Screen active=screen(second,1,"p2",2,"p2",true);
            round=1;
            if (active.hand().stream().noneMatch(card->card.name().equals("막기"))) {
                second.send("end"); round++;
                screen(first,round,"p1",1,"p1",true); screen(second,round,"p1",2,"p2",false);
                first.send("end");
                screen(first,round,"p2",1,"p1",false); active=screen(second,round,"p2",2,"p2",true);
            }
            Card guard=active.hand().stream().filter(card->card.name().equals("막기")).findFirst().orElseThrow();
            second.send("play "+guard.id()); second.await("대상을 다시 고르세요");
            second.send(play(guard,"p1"));
            first.await("p2: 막기 → p1 보호막 6"); second.await("p2: 막기 → p1 보호막 6");
            Screen ally=screen(first,round,"p2",1,"p1",false);
            active=screen(second,round,"p2",2,"p2",false);
            if (ally.shield()!=6) { throw new AssertionError("아군 보호막: "+ally); }
            pass("two consoles: missing ally target rejected, GUARD gives ally shield 6 and identical logs");

            second.send("hand"); List<Card> remaining=hand(second,active.handSize());
            while (true) {
                int energy=active.energy();
                Optional<Card> affordable=remaining.stream().filter(card->card.cost()<=energy).findFirst();
                if (affordable.isEmpty()) { break; }
                second.send(play(affordable.orElseThrow(),"p2"));
                screen(first,round,"p2",1,"p1",false);
                active=screen(second,round,"p2",2,"p2",false);
                second.send("hand"); remaining=hand(second,active.handSize());
            }
            if(active.energy()!=0) { throw new AssertionError("기력 0이 아님: "+active.energy()); }
            second.send(play(remaining.getFirst(),"p2")); second.await("기력이 부족합니다");
            second.send(play(guard,"p1")); second.await("손패에 없는 카드입니다");
            second.send("status");
            Screen after=screen(second,round,"p2",2,"p2",false);
            if (active.energy()!=after.energy() || active.handSize()!=after.handSize()) { throw new AssertionError("거절 뒤 상태 변경"); }
            pass("two consoles: insufficient energy, used card rejection and unchanged status");
            first.send("leave"); first.exits(); second.send("leave"); second.exits(); pairServer.stop();
        } finally {
            StringBuilder transcript=new StringBuilder();
            for (App app:apps) {
                app.close(); transcript.append("=== ").append(app.name).append(" ===\n");
                synchronized(app.transcript) { for(String line:app.transcript) { transcript.append(line).append('\n'); } }
            }
            Files.writeString(Path.of("build/battle-card-smoke-transcript.txt"),transcript,StandardCharsets.UTF_8);
        }
    }
}
