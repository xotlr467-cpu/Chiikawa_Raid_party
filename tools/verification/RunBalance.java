import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.EffectKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.model.TargetKind;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RunEntries;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.server.run.Run;
import chiikawa.server.run.RunResult;
import chiikawa.server.run.RunResult.Outgoing;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.TreeMap;

/**
 * 004 US5 밸런스 측정 (SC-006~SC-008). 서버 로직(Run)만으로 한 판을 자동으로 끝까지 돌린다.
 * 자동 플레이 방식: 투표는 무작위, 보상은 첫 후보, 강화는 첫 카드, 카드는 쓸 수 있는 것부터
 * (우라! → 다친 아군 회복 → 공격 → 나머지), 대상은 몬스터 또는 HP가 가장 낮은 아군.
 * 캐릭터는 판마다 우사기·치이카와·하치와레를 돌아가며 맡는다. 시간 초과는 일어나지 않는다.
 *
 * <p>사용법: {@code RunBalance <인원 1~3> <판 수> [씨앗]}
 */
public class RunBalance {

    static final Character[] CHARACTERS = {Character.USAGI, Character.CHIIKAWA, Character.HACHIWARE};

    record Trial(boolean victory, int floor, int totalRounds) {}

    /** 판 하나를 돌리는 동안 각자가 받은 마지막 메시지를 들고 있는다. */
    static final class Table {
        final Run run;
        final List<String> names;
        final Random random;
        final Map<String, List<HandCard>> hands = new HashMap<>();
        final Map<String, List<ChoiceOption>> choices = new HashMap<>();
        Message battle;
        Message state;

        Table(Run run, List<String> names, Random random) {
            this.run = run;
            this.names = names;
            this.random = random;
        }

        boolean apply(RunResult result) {
            if (!(result instanceof RunResult.Accepted accepted)) {
                return false;
            }
            for (Outgoing outgoing : accepted.messages()) {
                Message message = outgoing.message();
                switch (message.type()) {
                    case HAND -> hands.put(outgoing.to(), HandCard.decodeList(field(message, Message.CARDS)));
                    case CHOICES -> choices.put(outgoing.to(), ChoiceOption.decodeList(field(message, Message.OPTIONS)));
                    case BATTLE_STATE -> battle = message;
                    case RUN_STATE -> state = message;
                    default -> { }
                }
            }
            return true;
        }
    }

    static String field(Message message, String key) {
        return message.field(key).orElse("");
    }

    static Trial trial(int players, int number, long seed) {
        Random random = new Random(seed);
        List<PlayerEntry> room = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < players; i++) {
            String name = "p" + (i + 1);
            names.add(name);
            room.add(new PlayerEntry(name, CHARACTERS[(number + i) % CHARACTERS.length], true));
        }
        Table table = new Table(new Run(room, random), names, random);
        table.apply(table.run.start());
        for (int step = 0; step < 100_000 && !table.run.phase().isOver(); step++) {
            switch (table.run.phase()) {
                case VOTE, EVENT -> vote(table);
                case BATTLE -> act(table);
                case REWARD, UPGRADE, REMOVE -> pick(table);
                case SHOP -> table.apply(table.run.timeout(table.run.timerSeq()));
                default -> throw new IllegalStateException();
            }
        }
        if (!table.run.phase().isOver()) {
            throw new AssertionError("판이 끝나지 않음");
        }
        return new Trial(table.run.phase() == RunPhase.VICTORY, table.run.floor(), table.run.totalRounds());
    }

    static void vote(Table table) {
        List<String> options = RunEntries.decodeIds(field(table.state, Message.OPTIONS));
        long seq = table.run.timerSeq();
        for (String name : table.names) {
            if (table.run.timerSeq() != seq) {
                return;
            }
            table.apply(table.run.vote(name, options.get(table.random.nextInt(options.size()))));
        }
    }

    static void pick(Table table) {
        for (String name : RunEntries.decodeIds(field(table.state, Message.WAITING))) {
            List<ChoiceOption> options = table.choices.getOrDefault(name, List.of());
            table.apply(table.run.choose(name, options.isEmpty() ? Message.SKIP : options.getFirst().id()));
            if (!table.run.phase().isChoosing()) {
                return;
            }
        }
    }

    static void act(Table table) {
        String turn = field(table.battle, Message.TURN);
        List<BattlePlayerEntry> everyone = BattlePlayerEntry.decodeList(field(table.battle, Message.PLAYERS));
        BattlePlayerEntry me = everyone.stream().filter(p -> p.nickname().equals(turn)).findFirst().orElseThrow();
        List<BattlePlayerEntry> allies = everyone.stream().filter(p -> p.state().equals("ALIVE")).toList();
        Optional<String[]> choice = choose(table.hands.getOrDefault(turn, List.of()), me, allies);
        if (choice.isEmpty() || !table.apply(table.run.play(turn, choice.get()[0], choice.get()[1]))) {
            table.apply(table.run.endTurn(turn));
        }
    }

    static boolean has(CardRef card, EffectKind kind) {
        return card.effects().stream().anyMatch(effect -> effect.kind() == kind);
    }

    /** @return {카드 번호, 대상(없으면 null)} */
    static Optional<String[]> choose(List<HandCard> hand, BattlePlayerEntry me, List<BattlePlayerEntry> allies) {
        List<HandCard> affordable = hand.stream().filter(card -> card.card().cost() <= me.energy()).toList();
        Optional<BattlePlayerEntry> hurt = allies.stream().filter(p -> p.hp() < p.maxHp())
                .min(Comparator.comparingInt(BattlePlayerEntry::hp));
        Optional<HandCard> chosen = affordable.stream()
                .filter(card -> has(card.card(), EffectKind.GAIN_ENERGY) && me.hp() > 2).findFirst();
        if (chosen.isEmpty() && hurt.isPresent()) {
            chosen = affordable.stream().filter(card -> has(card.card(), EffectKind.HEAL)).findFirst();
        }
        if (chosen.isEmpty()) {
            chosen = affordable.stream().filter(card -> has(card.card(), EffectKind.DAMAGE)).findFirst();
        }
        if (chosen.isEmpty()) {
            chosen = affordable.stream().filter(card -> !has(card.card(), EffectKind.GAIN_ENERGY)).findFirst();
        }
        if (chosen.isEmpty()) {
            return Optional.empty();
        }
        HandCard card = chosen.get();
        String target = null;
        if (card.card().target() == TargetKind.ALLY) {
            target = (has(card.card(), EffectKind.HEAL) && hurt.isPresent() ? hurt.get()
                    : allies.stream().min(Comparator.comparingInt(BattlePlayerEntry::hp)).orElse(me)).nickname();
        }
        return Optional.of(new String[] {card.id(), target});
    }

    public static void main(String[] args) {
        int players = Integer.parseInt(args[0]);
        int count = Integer.parseInt(args[1]);
        long seed = args.length > 2 ? Long.parseLong(args[2]) : 2026;
        List<Trial> trials = new ArrayList<>();
        for (int number = 0; number < count; number++) {
            trials.add(trial(players, number, seed * 1000 + number));
        }
        double rounds = trials.stream().mapToInt(Trial::totalRounds).average().orElse(0);
        long wins = trials.stream().filter(Trial::victory).count();
        long early = trials.stream().filter(t -> !t.victory() && t.floor() < chiikawa.server.run.RunMap.MID_BOSS_FLOOR).count();
        Map<Integer, Integer> lostAt = new TreeMap<>();
        trials.stream().filter(t -> !t.victory()).forEach(t -> lostAt.merge(t.floor(), 1, Integer::sum));
        int min = trials.stream().mapToInt(Trial::totalRounds).min().orElse(0);
        int max = trials.stream().mapToInt(Trial::totalRounds).max().orElse(0);
        System.out.printf(Locale.ROOT, "%d인 %d판: 총 라운드 평균 %.1f (최소 %d, 최대 %d), 최종 승리 %d%%, "
                + "중간보스 전 패배 %d%%, 진 층 %s%n", players, count, rounds, min, max,
                wins * 100 / count, early * 100 / count, lostAt);
    }
}
