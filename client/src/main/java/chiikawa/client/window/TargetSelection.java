package chiikawa.client.window;

import chiikawa.client.BattleView;
import java.util.List;
import java.util.Optional;

/** Immutable selection state refreshed from the latest authoritative battle state. */
public record TargetSelection(String cardId, List<String> candidates) {
    public TargetSelection {
        candidates = List.copyOf(candidates);
    }

    public static List<String> candidates(BattleView battle) {
        return battle.players().stream().filter(player -> "ALIVE".equals(player.state()))
                .map(player -> player.nickname()).toList();
    }

    public static Optional<TargetSelection> start(String cardId, BattleView battle) {
        synchronized (battle) {
            var card = battle.hand().stream().filter(entry -> entry.id().equals(cardId)).findFirst();
            if (card.isEmpty()) return Optional.empty();
            var choice = CardChoice.from(card.get(), battle);
            if (!choice.usable() || !choice.needsTarget()) return Optional.empty();
            var candidates = candidates(battle);
            return candidates.isEmpty() ? Optional.empty()
                    : Optional.of(new TargetSelection(cardId, candidates));
        }
    }

    public Optional<TargetSelection> refresh(BattleView battle) {
        return refresh(battle, ScreenState.BATTLE);
    }

    public Optional<TargetSelection> refresh(BattleView battle, ScreenState screen) {
        return screen == ScreenState.BATTLE ? start(cardId, battle) : Optional.empty();
    }
}
