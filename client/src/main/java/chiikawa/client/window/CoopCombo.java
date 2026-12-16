package chiikawa.client.window;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.EffectKind;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 협동 콤보 판정. 서버가 승인한 BATTLE_LOG만 읽어, 파티원이 걸어 준 강화를 지닌 채 연타를 쓴 순간을 찾는다.
 * 자기에게 건 강화는 콤보가 아니다. 강화는 서버처럼 큰 값이 남고(같으면 나중 것), 공격 카드를 쓰면 사라지며,
 * BATTLE_STATE에서 강화가 0이 된 사람은 지운다. 전투가 끝나면 모두 비운다. 연출만 고르고 규칙은 건드리지 않는다.
 */
final class CoopCombo {
    /** 콤보 한 번. giver가 준 강화(bonus)를 지닌 striker가 연타를 썼다. */
    record Burst(String giver, String striker, int bonus, boolean upgraded) {
        String text() { return "협동 콤보! " + giver + " + " + striker; }
        String accessibleText() {
            return "협동 콤보, " + giver + "의 강화 " + bonus + "로 " + striker + " 연타" + (upgraded ? " 강화판" : "");
        }
    }

    private record Source(String giver, int amount) {}

    private final Map<String, Source> sources = new HashMap<>();
    private final List<Burst> pending = new ArrayList<>();

    /** 승인된 전투 기록 하나. 몬스터 행동과 읽을 수 없는 기록은 무시한다. */
    void log(Message message) {
        if (message.type() != MessageType.BATTLE_LOG) return;
        String actor = message.field(Message.ACTOR).orElse("");
        String action = message.field(Message.ACTION).orElse("");
        if (actor.isEmpty() || BattleEntries.MONSTER_TARGET.equals(actor)) return;
        CardRef card;
        try {
            card = CardRef.parse(action);
        } catch (IllegalArgumentException notCard) {
            // 쓰러짐·나감은 강화도 함께 사라진다. 시간 초과의 만료는 BATTLE_STATE가 알려 준다.
            if ("DOWN".equals(action) || "LEFT".equals(action)) sources.remove(actor);
            return;
        }
        List<BattleEntries.EffectEntry> effects;
        try {
            effects = BattleEntries.EffectEntry.decodeList(message.field(Message.EFFECTS).orElse(""));
        } catch (IllegalArgumentException unreadable) {
            effects = List.of();
        }
        boolean attacks = card.effects().stream().anyMatch(effect -> effect.kind() == EffectKind.DAMAGE);
        Source before = sources.get(actor);
        if (card.effects().stream().anyMatch(e -> e.kind() == EffectKind.DAMAGE && e.hits() > 1) && before != null && !before.giver().equals(actor)) {
            pending.add(new Burst(before.giver(), actor, before.amount(), card.upgraded()));
        }
        for (var effect : effects) {
            if (!"BUFF".equals(effect.kind()) || BattleEntries.MONSTER_TARGET.equals(effect.target())) continue;
            var current = sources.get(effect.target());
            if (current == null || effect.amount() >= current.amount()) {
                sources.put(effect.target(), new Source(actor, effect.amount()));
            }
        }
        // 서버는 공격 카드를 다 처리한 뒤 쓴 사람의 강화를 없앤다.
        if (attacks) sources.remove(actor);
    }

    /** 서버가 확정한 상태로 맞춘다. 강화가 없어졌거나 자리에 없는 사람의 출처는 지운다. */
    void sync(List<BattleEntries.BattlePlayerEntry> players) {
        Set<String> buffed = players.stream().filter(player -> player.buff() > 0)
                .map(BattleEntries.BattlePlayerEntry::nickname).collect(Collectors.toSet());
        sources.keySet().retainAll(buffed);
    }

    /** 전투가 끝나면 강화 출처를 모두 버린다. 이미 고른 연출은 그대로 둔다. */
    void endBattle() { sources.clear(); }

    /** 새 전투·처음 화면으로 돌아갈 때. 남은 연출도 버린다. */
    void reset() {
        sources.clear();
        pending.clear();
    }

    /** 아직 보이지 않은 콤보. 한 번만 꺼낸다. */
    List<Burst> take() {
        var bursts = List.copyOf(pending);
        pending.clear();
        return bursts;
    }

    /** 시험용: 지금 협동 강화를 지닌 사람(자기 강화 제외). */
    boolean hasCoopBuff(String nickname) {
        var source = sources.get(nickname);
        return source != null && !source.giver().equals(nickname);
    }
}
