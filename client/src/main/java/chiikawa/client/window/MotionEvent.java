package chiikawa.client.window;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.EffectKind;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import java.util.ArrayList;
import java.util.List;

/** Presentation only: consume approved logs, never predict game state from clicks. */
record MotionEvent(String target, CharacterMotion motion) {
    static List<MotionEvent> from(Message message) {
        if (message.type() != MessageType.BATTLE_LOG) return List.of();
        var events = new ArrayList<MotionEvent>();
        String actor = message.field(Message.ACTOR).orElse("");
        if (actor.equals(BattleEntries.MONSTER_TARGET)) {
            events.add(new MotionEvent(actor, CharacterMotion.ATTACK));
        }
        try {
            var effects = CardRef.parse(message.field(Message.ACTION).orElse("")).effects();
            if (effects.stream().anyMatch(e -> e.kind() == EffectKind.DAMAGE)) {
                events.add(new MotionEvent(actor, CharacterMotion.ATTACK));
            } else if (effects.stream().anyMatch(e -> e.kind() == EffectKind.HEAL || e.kind() == EffectKind.BUFF)) {
                events.add(new MotionEvent(actor, CharacterMotion.SUPPORT));
            }
        } catch (IllegalArgumentException ignored) {
            // Monster actions, TIMEOUT, DOWN, LEFT are not cards.
        }
        BattleEntries.EffectEntry.decodeList(message.field(Message.EFFECTS).orElse("")).stream()
                .filter(e -> e.kind().equals("DAMAGE") && e.amount() > 0)
                .map(BattleEntries.EffectEntry::target).distinct()
                .forEach(target -> events.add(new MotionEvent(target, CharacterMotion.HIT)));
        return List.copyOf(events);
    }
}
