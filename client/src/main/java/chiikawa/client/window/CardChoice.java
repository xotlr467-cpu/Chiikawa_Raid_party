package chiikawa.client.window;

import chiikawa.client.BattleView;
import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.TargetKind;
import chiikawa.common.protocol.BattleEntries.HandCard;

/** Presentation decisions; insufficient energy is advisory, leaving validation to the server. */
public record CardChoice(String id, CardRef card, boolean dimmed, boolean usable) {
    public static CardChoice from(HandCard card, BattleView battle) {
        synchronized (battle) {
            var own = battle.players().stream()
                    .filter(player -> player.nickname().equals(battle.nickname())).findFirst();
            int energy = own.map(player -> player.energy()).orElse(0);
            boolean usable = battle.isMyTurn()
                    && own.map(player -> "ALIVE".equals(player.state())).orElse(false);
            return new CardChoice(card.id(), card.card(), energy < card.card().cost(), usable);
        }
    }

    public CardKind kind() { return card.kind(); }
    public boolean upgraded() { return card.upgraded(); }
    public String name() { return card.displayName(); }
    public int cost() { return card.cost(); }
    public String description() { return card.description(); }
    public boolean needsTarget() { return card.target() == TargetKind.ALLY; }
}
