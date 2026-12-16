package chiikawa.client.window;

import chiikawa.client.BattleView;
import chiikawa.common.model.CardEffect;
import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRarity;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.EffectKind;
import chiikawa.common.model.TargetKind;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Presentation decisions; insufficient energy is advisory, leaving validation to the server.
 *
 * @param buff 내 강화 수치. 공격 예상 피해에 한 번마다 더한다 (서버 EffectResolver와 같은 규칙)
 */
public record CardChoice(String id, CardRef card, boolean dimmed, boolean usable, int buff) {
    public static CardChoice from(HandCard card, BattleView battle) {
        synchronized (battle) {
            var own = battle.players().stream()
                    .filter(player -> player.nickname().equals(battle.nickname())).findFirst();
            int energy = own.map(player -> player.energy()).orElse(0);
            boolean usable = battle.isMyTurn()
                    && own.map(player -> "ALIVE".equals(player.state())).orElse(false);
            int buff = own.map(player -> player.buff()).orElse(0);
            return new CardChoice(card.id(), card.card(), energy < card.card().cost(), usable, buff);
        }
    }

    public CardKind kind() { return card.kind(); }
    public boolean upgraded() { return card.upgraded(); }
    public String name() { return card.displayName(); }
    public int cost() { return card.cost(); }
    public String description() { return card.description(); }
    public boolean needsTarget() { return card.target() == TargetKind.ALLY; }
    public CardRarity rarity() { return card.rarity(); }

    /** 손패 그림 왼쪽 위에 보일 등급 표시. 기본 카드는 표시하지 않는다. */
    public Optional<String> rarityBadge() {
        return rarity().special() ? Optional.of(rarity().displayName()) : Optional.empty();
    }

    /** 몬스터 보호막을 깎기 전, 강화를 더한 공격 피해의 합계. 공격 카드가 아니면 0. */
    public int expectedDamage() {
        int total = 0;
        for (CardEffect effect : card.effects()) {
            if (effect.kind() == EffectKind.DAMAGE) {
                total += (effect.amount() + buff) * effect.hits();
            }
        }
        return total;
    }

    /**
     * 카드 그림 위에 짧게 보일 예상 피해. 공격 카드가 아니면 빈 값.
     * 예: "예상 9", 연타는 "예상 4×3=12".
     */
    public Optional<String> damageBadge() {
        List<String> parts = new ArrayList<>();
        boolean multi = false;
        for (CardEffect effect : card.effects()) {
            if (effect.kind() != EffectKind.DAMAGE) continue;
            int perHit = effect.amount() + buff;
            if (effect.hits() > 1) {
                parts.add(perHit + "×" + effect.hits());
                multi = true;
            } else {
                parts.add(String.valueOf(perHit));
            }
        }
        if (parts.isEmpty()) return Optional.empty();
        String body = String.join("+", parts);
        return Optional.of("예상 " + (multi || parts.size() > 1 ? body + "=" + expectedDamage() : body));
    }

    /** 예상 피해 아래 작은 글씨: 방어 전 수치임을 밝히고, 강화가 들어갔으면 그 값도 보인다. */
    public String damageNote() {
        return "방어 전" + (buff > 0 ? " · 강화+" + buff : "");
    }

    /** 화면 낭독기와 툴팁용 긴 설명. 방어 전 수치임과 강화 포함 여부를 밝힌다. */
    public Optional<String> damageDetail() {
        return damageBadge().map(badge -> "예상 피해 " + expectedDamage() + " (몬스터 보호막 적용 전"
                + (buff > 0 ? ", 내 강화 +" + buff + " 포함" : "") + ")");
    }
}
