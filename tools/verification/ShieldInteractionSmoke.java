import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** 첫 주먹질의 무작위 대상 모두에게 보호막 6을 주고 실제 피해 2를 확인한다. */
public class ShieldInteractionSmoke extends BattleResultSmoke {
    static boolean attempt(int number) throws Exception {
        App server=server("shield-server-"+number); int port=port(server);
        App first=client("p1",port); first.lobby();
        App second=client("p2",port); first.lobby(); second.lobby();
        first.send("select usagi"); first.lobby(); second.lobby();
        second.send("select chiikawa"); first.lobby(); second.lobby();
        first.send("ready"); first.lobby(); second.lobby(); second.send("ready"); leaderStart(first);
        frame(first,"p1"); frame(second,"p2");
        second.send("play c999"); second.await("지금은 내 차례가 아닙니다");
        first.send("status"); second.send("status");
        Frame unchangedFirst=frame(first,"p1"); Frame unchangedSecond=frame(second,"p2");
        if(!unchangedFirst.turn().equals("p1") || !unchangedSecond.turn().equals("p1")
                || unchangedFirst.monsterHp()!=80 || unchangedFirst.hp()!=30 || unchangedSecond.hp()!=40) {
            throw new AssertionError("차례 아닌 카드 요청 뒤 상태 변경");
        }
        first.send("end"); frame(first,"p1"); Frame active=frame(second,"p2");
        List<Card> guards=hand(second,active.handSize()).stream().filter(card->card.name().equals("막기")).toList();
        boolean checked=false;
        if(guards.size()>=2) {
            second.send("play "+guards.get(0).id()+" p1"); frame(first,"p1"); frame(second,"p2");
            second.send("play "+guards.get(1).id()+" p2"); frame(first,"p1"); frame(second,"p2");
            second.send("end");
            String firstLog=first.await("큰괴물: 주먹질 → ");
            String secondLog=second.await("큰괴물: 주먹질 → ");
            if(!firstLog.equals(secondLog) || !firstLog.contains("보호막 흡수 6") || !firstLog.contains("피해 2")) {
                throw new AssertionError("보호막/실피해 기록 불일치: "+firstLog);
            }
            Frame a=frame(first,"p1"); Frame b=frame(second,"p2");
            if(a.hp()+b.hp()!=68 || a.round()!=2 || !a.turn().equals("p1")) {
                throw new AssertionError("보호막 뒤 HP 또는 다음 차례 불일치");
            }
            pass("B2/B5: out-of-turn PLAY rejected without changes; both consoles report shield absorbs 6 then HP damage 2");
            checked=true;
        }
        first.send("leave"); first.exits(); second.send("leave"); second.exits(); server.stop();
        return checked;
    }
    public static void main(String[] args) throws Exception {
        try {
            boolean checked=false;
            // 시작 손패가 무작위이므로 막기 2장이 있는 첫 판에서 확인한다. 수치는 바꾸지 않는다.
            for(int attempt=1;attempt<=20 && !checked;attempt++) { checked=attempt(attempt); }
            if(!checked) { throw new AssertionError("막기 두 장인 시작 손패를 관찰하지 못함"); }
        } finally {
            StringBuilder transcript=new StringBuilder();
            for(App app:apps) {
                app.close(); transcript.append("=== ").append(app.name).append(" ===\n");
                synchronized(app.transcript) { for(String line:app.transcript) { transcript.append(line).append('\n'); } }
            }
            Files.writeString(Path.of("build/shield-interaction-transcript.txt"),transcript,StandardCharsets.UTF_8);
        }
    }
}
