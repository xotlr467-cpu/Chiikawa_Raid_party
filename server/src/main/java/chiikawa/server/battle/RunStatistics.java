package chiikawa.server.battle;

import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.ResultStats;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 한 판의 누적. Battle과 함께 GameLoop 단일 스레드에서만 사용한다. */
public final class RunStatistics {
    private static final int DAMAGE = 0, SHIELD = 1, BLOCKED = 2, HEAL = 3, CARDS = 4, DOWNS = 5;
    private static final class Values {
        final int[] counts = new int[6];
        boolean left;
    }
    private final Map<String, Values> players = new LinkedHashMap<>();

    public RunStatistics(List<String> names) {
        names.forEach(name -> players.put(name, new Values()));
    }

    /** 검증을 통과한 카드의 실제 효과를 처리 직후 센다. */
    void card(String actor, List<EffectEntry> effects) {
        add(actor, CARDS, 1);
        for (EffectEntry effect : effects) {
            switch (effect.kind()) {
                case "DAMAGE" -> {
                    if (effect.target().equals(BattleEntries.MONSTER_TARGET)) add(actor, DAMAGE, effect.amount());
                }
                case "SHIELD" -> add(actor, SHIELD, effect.amount());
                case "HEAL" -> add(actor, HEAL, effect.amount());
                default -> { }
            }
        }
    }

    void blocked(List<EffectEntry> effects) {
        effects.stream().filter(e -> e.kind().equals("BLOCKED"))
                .forEach(e -> add(e.target(), BLOCKED, e.amount()));
    }
    void down(String name) { add(name, DOWNS, 1); }
    public void leave(String name) {
        var value = players.get(name);
        if (value != null) value.left = true;
    }
    private void add(String name, int counter, int amount) {
        var value = players.get(name);
        if (value != null && !value.left && amount > 0) {
            value.counts[counter] = (int) Math.min(Integer.MAX_VALUE, (long) value.counts[counter] + amount);
        }
    }
    public ResultStats snapshot() {
        var rows = players.entrySet().stream().map(e -> {
            var v = e.getValue(); var c = v.counts;
            return new ResultStats.Row(e.getKey(), v.left, c[DAMAGE], c[SHIELD], c[BLOCKED], c[HEAL], c[CARDS], c[DOWNS]);
        }).toList();
        return new ResultStats(rows, leader(DAMAGE), leader(SHIELD), leader(HEAL));
    }
    private int leader(int counter) {
        int best = 0, winner = 0, seat = 0;
        for (var value : players.values()) {
            seat++;
            if (value.counts[counter] > best) { best = value.counts[counter]; winner = seat; }
        }
        return winner;
    }
}
