package chiikawa.client.window;

import chiikawa.client.BattleView;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 전투 화면 위쪽의 차례 순서와 몬스터 다음 행동 예고를 서버가 보낸 상태(BattleView)에서 그대로 읽는다.
 * 서버 규칙: 살아 있는 사람이 들어온 순서대로 행동하고 마지막에 몬스터가 행동한다.
 * 단일 공격은 서버가 확정한 대상만 표시한다. JavaFX를 모른다.
 */
final class BattleReadout {
    private BattleReadout() {}

    /** 차례 순서의 한 칸. 몬스터 칸은 character가 null이다. */
    record TurnSlot(String key, String name, Character character, boolean current, boolean self) {
        boolean monster() { return character == null; }
    }

    /** 몬스터 공격이 닿는 범위. */
    enum Reach { ALL, RANDOM_ONE, NONE }

    /**
     * 다음 행동 예고. base는 행동에 적힌 피해, effective는 지금 쌓인 몬스터 강화를 더한 피해다(보호막에 막히기 전 값).
     * warned는 공격받을 생존자 이름이다. 대상 정보가 없는 구버전 단일 공격은 비워 둔다.
     */
    record Intent(MonsterAction action, Reach reach, int base, int effective, List<String> warned) {
        int bonus() { return effective - base; }

        /** 예고 전체 글. 예: "다음 행동: 주먹질 · 무작위 한 명에게 피해 10 (기본 8 + 강화 2)". */
        String text() { return texts().get(0); }

        /**
         * 긴 것부터 짧은 것 순서의 예고 글. 무대가 좁으면 한 줄에 드는 가장 긴 글을 쓴다.
         * 줄이는 순서: "다음 행동:" 머리말 → 피해 내역을 짧게 → 내역과 "공격 안 함"을 뺀다. 범위와 최종 피해는 늘 남는다.
         */
        List<String> texts() {
            String name = action.displayName() + " · ";
            String full = parts(bonus() > 0 ? " (기본 " + base + " + 강화 " + bonus() + ")" : "", true);
            String brief = parts(bonus() > 0 ? " (" + base + "+강화 " + bonus() + ")" : "", true);
            return List.of("다음 행동: " + name + full, name + brief, name + parts("", reach != Reach.NONE
                    || (action.shield() == 0 && action.buff() == 0)));
        }

        private String parts(String breakdown, boolean sayNoAttack) {
            List<String> parts = new ArrayList<>();
            switch (reach) {
                case ALL -> parts.add("모두에게 피해 " + effective + breakdown);
                case RANDOM_ONE -> parts.add((warned.isEmpty() ? "무작위 한 명" : warned.getFirst())
                        + "에게 피해 " + effective + breakdown);
                case NONE -> { if (sayNoAttack) parts.add("공격 안 함"); }
            }
            if (action.shield() > 0) parts.add("보호막 " + action.shield());
            if (action.buff() > 0) parts.add("다음 공격 +" + action.buff());
            return String.join(", ", parts);
        }

        /** 공격받을 우리 편 머리 위 표시. */
        String warning() { return "공격 예고 " + effective; }
    }

    /** 살아 있는 사람(서버 순서) 다음에 몬스터. 전투가 끝났으면 아무도 지금 차례가 아니다. */
    static List<TurnSlot> turnOrder(BattleView battle) {
        boolean ongoing = "ONGOING".equals(battle.result());
        String turn = ongoing ? battle.turn() : "";
        String me = battle.nickname();
        List<TurnSlot> slots = new ArrayList<>();
        for (var player : battle.players()) {
            if (!"ALIVE".equals(player.state())) continue;
            slots.add(new TurnSlot(player.nickname(), player.nickname(), player.character(),
                    player.nickname().equals(turn), player.nickname().equals(me)));
        }
        var monster = battle.monster();
        if (monster != null) {
            slots.add(new TurnSlot(BattleEntries.MONSTER_TARGET, monster.name(), null,
                    BattleEntries.MONSTER_TARGET.equals(turn), false));
        }
        return slots;
    }

    /** 몬스터가 없거나(첫 상태 전) 전투가 끝났으면 예고하지 않는다. */
    static Optional<Intent> intent(BattleView battle) {
        var monster = battle.monster();
        if (monster == null || !"ONGOING".equals(battle.result())) return Optional.empty();
        MonsterAction action = monster.intent();
        // 서버(Battle.monsterAttack): 피해 = 행동 피해 + 몬스터 강화. 한 명 피해와 모두 피해를 함께 가진 행동은 없다.
        Reach reach = action.damageAll() > 0 ? Reach.ALL : action.damageOne() > 0 ? Reach.RANDOM_ONE : Reach.NONE;
        int base = action.hit();
        int effective = reach == Reach.NONE ? 0 : base + monster.buff();
        String target = battle.intentTarget();
        List<String> warned = battle.players().stream()
                .filter(player -> "ALIVE".equals(player.state()))
                .map(player -> player.nickname())
                .filter(name -> reach == Reach.ALL || (reach == Reach.RANDOM_ONE && name.equals(target)))
                .toList();
        return Optional.of(new Intent(action, reach, reach == Reach.NONE ? 0 : base, effective, warned));
    }
}
