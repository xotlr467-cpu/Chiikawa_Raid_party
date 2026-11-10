package chiikawa.client.window;

import chiikawa.client.BattleView;
import chiikawa.common.model.CardKind;
import chiikawa.common.model.TargetKind;
import chiikawa.common.protocol.BattleEntries.HandCard;

/** Presentation decisions; insufficient energy is advisory, leaving validation to the server. */
public record CardChoice(String id, CardKind kind, boolean upgraded, boolean dimmed, boolean usable) {
    public static CardChoice from(HandCard card, BattleView battle) {
        synchronized (battle) {
            var own = battle.players().stream()
                    .filter(player -> player.nickname().equals(battle.nickname())).findFirst();
            int energy = own.map(player -> player.energy()).orElse(0);
            boolean usable = battle.isMyTurn()
                    && own.map(player -> "ALIVE".equals(player.state())).orElse(false);
            return new CardChoice(card.id(), card.kind(), card.upgraded(), energy < card.kind().cost(), usable);
        }
    }

    public String name() { return new chiikawa.common.model.CardRef(kind, upgraded).displayName(); }
    public int cost() { return kind.cost(); }
    public String description() { return upgraded ? kind.upgradedDescription() : kind.description(); }
    public boolean needsTarget() { return kind.target() == TargetKind.ALLY; }
}
