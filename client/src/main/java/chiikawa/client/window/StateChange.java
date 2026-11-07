package chiikawa.client.window;

import chiikawa.client.BattleView;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Pure, ordered visual differences between two immutable battle snapshots. */
public record StateChange(Kind kind, String target, int amount) {
    public enum Kind { HP_DOWN, HP_UP, SHIELD_UP, MY_TURN }

    public record Snapshot(int round, String turn, String result, MonsterEntry monster,
                           List<BattlePlayerEntry> players) {
        public Snapshot {
            players = List.copyOf(players);
        }

        public static Snapshot capture(BattleView battle) {
            synchronized (battle) {
                return battle.round() == 0 ? null : new Snapshot(battle.round(), battle.turn(),
                        battle.result(), battle.monster(), battle.players());
            }
        }
    }

    public static List<StateChange> between(Snapshot previous, Snapshot current, String nickname) {
        if (previous == null || current == null) return List.of();
        var changes = new ArrayList<StateChange>();
        if (previous.monster() != null && current.monster() != null) {
            append(changes, BattleEntries.MONSTER_TARGET, previous.monster().hp(), current.monster().hp(),
                    previous.monster().shield(), current.monster().shield());
        }
        for (var player : current.players()) {
            previous.players().stream().filter(old -> old.nickname().equals(player.nickname()))
                    .findFirst().ifPresent(old -> append(changes, player.nickname(), old.hp(), player.hp(),
                            old.shield(), player.shield()));
        }
        if (nickname != null && "ONGOING".equals(current.result()) && nickname.equals(current.turn())
                && (!Objects.equals(previous.turn(), current.turn()) || previous.round() != current.round())) {
            changes.add(new StateChange(Kind.MY_TURN, nickname, 0));
        }
        return List.copyOf(changes);
    }

    private static void append(List<StateChange> changes, String target,
                               int oldHp, int hp, int oldShield, int shield) {
        if (hp < oldHp) changes.add(new StateChange(Kind.HP_DOWN, target, oldHp - hp));
        if (hp > oldHp) changes.add(new StateChange(Kind.HP_UP, target, hp - oldHp));
        if (shield > oldShield) changes.add(new StateChange(Kind.SHIELD_UP, target, shield - oldShield));
    }
}
