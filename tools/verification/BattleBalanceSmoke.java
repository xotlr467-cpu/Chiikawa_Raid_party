import chiikawa.common.model.CardKind;
import chiikawa.common.model.EffectKind;
import chiikawa.common.model.TargetKind;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** 실제 콘솔 3개에서 서버 값을 읽어 행동을 고르는 10판 측정. 게임 수치는 바꾸지 않는다. */
public class BattleBalanceSmoke extends BattleResultSmoke {
    record Ally(String name,int hp,int maxHp) {}
    record Choice(Card card, String target) {}
    record Trial(int number,int round,String outcome) {}

    static CardKind kind(Card card) {
        return Arrays.stream(CardKind.values()).filter(kind->kind.displayName().equals(card.name())).findFirst().orElseThrow();
    }
    static List<Ally> alive(Frame state) {
        List<Ally> allies=new ArrayList<>();
        Pattern pattern=Pattern.compile("P[1-3] (\\S+) \\[.*?\\] HP ([0-9]+)/([0-9]+).*");
        for(String row:state.rows()) {
            Matcher match=pattern.matcher(row);
            if(match.matches() && Integer.parseInt(match.group(2))>0 && !row.contains("연결 끊김")) {
                allies.add(new Ally(match.group(1),Integer.parseInt(match.group(2)),Integer.parseInt(match.group(3))));
            }
        }
        return allies;
    }
    static Optional<Choice> choose(List<Card> hand,Frame state) {
        List<Card> affordable=hand.stream().filter(card->card.cost()<=state.energy()).toList();
        List<Ally> allies=alive(state);
        // 우라! → 회복이 필요한 아군 치료 → 공격 → 강화/방어. 같은 우선순위는 손패 순서다.
        Optional<Card> chosen=affordable.stream().filter(card->card.name().equals("우라!") && state.hp()>2).findFirst();
        Optional<Ally> hurt=allies.stream().filter(ally->ally.hp()<ally.maxHp())
                .min(Comparator.comparingInt(Ally::hp));
        if(chosen.isEmpty() && hurt.isPresent()) {
            chosen=affordable.stream().filter(card->kind(card).effects().stream().anyMatch(effect->effect.kind()==EffectKind.HEAL)).findFirst();
        }
        if(chosen.isEmpty()) {
            chosen=affordable.stream().filter(card->kind(card).effects().stream().anyMatch(effect->effect.kind()==EffectKind.DAMAGE)).findFirst();
        }
        if(chosen.isEmpty()) {
            chosen=affordable.stream().filter(card->!card.name().equals("우라!")).findFirst();
        }
        if(chosen.isEmpty()) { return Optional.empty(); }
        Card card=chosen.orElseThrow(); CardKind kind=kind(card);
        String target=null;
        if(kind.target()==TargetKind.ALLY) {
            if(kind.effects().stream().anyMatch(effect->effect.kind()==EffectKind.HEAL) && hurt.isPresent()) {
                target=hurt.orElseThrow().name();
            } else if(kind.effects().stream().anyMatch(effect->effect.kind()==EffectKind.BUFF)) {
                target=allies.stream().filter(ally->ally.name().equals("p1")).findFirst().orElse(allies.getFirst()).name();
            } else {
                target=allies.stream().min(Comparator.comparingInt(Ally::hp)).orElseThrow().name();
            }
        }
        return Optional.of(new Choice(card,target));
    }
    static Trial trial(int number) throws Exception {
        App server=server("balance-server-"+number); int port=port(server);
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
        Map<String,Frame> states=new LinkedHashMap<>();
        for(App app:clients) { states.put(app.name,frame(app,app.name)); }
        Frame current=states.get("p1");
        for(int action=0;action<1000 && !current.ended();action++) {
            String turn=current.turn();
            App active=clients.stream().filter(app->app.name.equals(turn)).findFirst().orElseThrow();
            Frame own=states.get(turn);
            active.send("hand"); List<Card> cards=hand(active,own.handSize());
            Optional<Choice> choice=choose(cards,own);
            String command=choice.map(value->"play "+value.card().id()+(value.target()==null?"":" "+value.target())).orElse("end");
            active.send(command);
            Frame previous=null;
            for(App app:clients) {
                Frame next=frame(app,app.name); states.put(app.name,next);
                if(previous!=null && (!previous.rows().equals(next.rows()) || !previous.turn().equals(next.turn())
                        || previous.monsterHp()!=next.monsterHp() || previous.round()!=next.round())) {
                    throw new AssertionError("3인 화면 불일치");
                }
                previous=next; current=next;
            }
        }
        if(!current.ended()) { throw new AssertionError("1000회 행동 안에 전투가 끝나지 않음"); }
        String outcome=current.monsterHp()==0?"VICTORY":"DEFEAT";
        for(App app:clients) { outcome(app,app.name,outcome.equals("VICTORY")?"승리!":"패배…"); }
        Trial result=new Trial(number,current.round(),outcome);
        System.out.println("TRIAL "+number+": "+outcome+" round="+result.round());
        for(App app:clients) { app.send("leave"); app.exits(); }
        server.stop();
        return result;
    }
    public static void main(String[] args) throws Exception {
        List<Trial> trials=new ArrayList<>();
        try {
            for(int number=1;number<=10;number++) { trials.add(trial(number)); }
            double average=trials.stream().mapToInt(Trial::round).average().orElseThrow();
            boolean meets=average>=5 && average<=10;
            StringBuilder csv=new StringBuilder("trial,round,outcome\n");
            for(Trial trial:trials) { csv.append(trial.number()).append(',').append(trial.round()).append(',').append(trial.outcome()).append('\n'); }
            Files.writeString(Path.of("build/battle-balance-results.csv"),csv,StandardCharsets.UTF_8);
            System.out.printf(Locale.ROOT,"SC-007 average=%.2f target=5..10 status=%s%n",average,meets?"PASS":"FAIL");
        } finally {
            StringBuilder transcript=new StringBuilder();
            for(App app:apps) {
                app.close(); transcript.append("=== ").append(app.name).append(" ===\n");
                synchronized(app.transcript) { for(String line:app.transcript) { transcript.append(line).append('\n'); } }
            }
            Files.writeString(Path.of("build/battle-balance-transcript.txt"),transcript,StandardCharsets.UTF_8);
        }
    }
}
