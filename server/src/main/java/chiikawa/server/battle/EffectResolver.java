package chiikawa.server.battle;

import chiikawa.common.model.CardEffect;
import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.EffectKind;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import java.util.ArrayList;
import java.util.List;

/**
 * 카드 효과를 적힌 순서대로 적용하고 일어난 변화를 돌려준다. 무작위를 쓰지 않으므로 같은 상황이면 결과도 같다.
 * 변화가 없으면 기록하지 않는다 (예: HP가 가득 찬 대상의 회복).
 */
final class EffectResolver {

    /** 자기 차례 중에 받은 강화는 이번 차례가 아니라 다음 차례 끝에 사라진다. */
    private static final int BUFF_TURNS_FROM_SELF = 2;
    private static final int BUFF_TURNS_FROM_OTHER = 1;

    private EffectResolver() {
    }

    /**
     * @param targets 카드 대상인 플레이어. 몬스터 대상 카드면 비어 있다. 피해 효과는 항상 몬스터에게 간다
     */
    static List<EffectEntry> resolve(CardKind kind, BattlePlayer user, List<BattlePlayer> targets, Monster monster) {
        return resolve(CardRef.of(kind), user, targets, monster);
    }

    /** 강화된 카드는 강화 효과로 처리한다 (004 FR-023). */
    static List<EffectEntry> resolve(CardRef card, BattlePlayer user, List<BattlePlayer> targets, Monster monster) {
        List<EffectEntry> log = new ArrayList<>();
        boolean attacked = false;
        int attackBonus = 0;
        // 021: 피해 효과가 있는 카드가 공격 카드다. 우사기의 이번 차례 세 번째 공격 카드면 타격당 +3.
        boolean attackCard = card.effects().stream().anyMatch(e -> e.kind() == EffectKind.DAMAGE);
        int passiveBonus = attackCard ? user.countAttackCard() : 0;
        for (CardEffect effect : card.effects()) {
            List<BattlePlayer> receivers = effect.onSelf() ? List.of(user) : targets;
            switch (effect.kind()) {
                case DAMAGE -> {
                    if (!attacked) {
                        // 017: "다음 공격 +N"은 이 카드의 공격에 쓰이고 사라진다. 같은 카드의 뒤 효과가 새로 걸 수 있다.
                        attackBonus = user.nextAttackBonus();
                        user.setNextAttackBonus(0);
                    }
                    attacked = true;
                    int damage = effect.amount() + user.buff() + attackBonus + passiveBonus;
                    for (int i = 0; i < effect.hits() && monster.hp() > 0; i++) {
                        hit(monster, damage, log);
                    }
                }
                case SHIELD -> receivers.forEach(receiver -> shield(receiver, effect.amount(), log));
                case HEAL -> receivers.forEach(receiver -> heal(receiver, effect.amount(), log));
                case BUFF -> receivers.forEach(receiver -> buff(receiver, user, effect.amount(), log));
                case GAIN_ENERGY -> {
                    user.setEnergy(user.energy() + effect.amount());
                    log.add(new EffectEntry(user.nickname(), "ENERGY", effect.amount()));
                }
                case LOSE_HP -> loseHp(user, effect.amount(), log);
                case DRAW -> addIfChanged(log, user.nickname(), "DRAW", user.drawExtra(effect.amount()));
                case NEXT_ATTACK -> receivers.forEach(receiver -> {
                    receiver.setNextAttackBonus(receiver.nextAttackBonus() + effect.amount());
                    log.add(new EffectEntry(receiver.nickname(), "NEXT_ATTACK", effect.amount()));
                });
                case NEXT_TURN_ENERGY -> receivers.forEach(receiver -> {
                    receiver.addPendingEnergy(effect.amount());
                    log.add(new EffectEntry(receiver.nickname(), "ENERGY_NEXT", effect.amount()));
                });
            }
        }
        if (attacked) {
            user.setBuff(0);
            user.setBuffTurnsLeft(0);
        }
        return log;
    }

    /** 피해 한 번. 보호막부터 깎고 남은 만큼 HP를 깎는다. 몬스터의 공격도 이것을 쓴다. */
    static void hit(Combatant target, int damage, List<EffectEntry> log) {
        int blocked = Math.min(target.shield(), damage);
        int hpLost = Math.min(target.hp(), damage - blocked);
        target.setShield(target.shield() - blocked);
        target.setHp(target.hp() - hpLost);
        addIfChanged(log, target.logName(), "BLOCKED", blocked);
        addIfChanged(log, target.logName(), "DAMAGE", hpLost);
    }

    private static void shield(BattlePlayer receiver, int amount, List<EffectEntry> log) {
        receiver.setShield(receiver.shield() + amount);
        log.add(new EffectEntry(receiver.nickname(), "SHIELD", amount));
    }

    private static void heal(BattlePlayer receiver, int amount, List<EffectEntry> log) {
        int before = receiver.hp();
        receiver.setHp(before + amount);
        addIfChanged(log, receiver.nickname(), "HEAL", receiver.hp() - before);
    }

    private static void buff(BattlePlayer receiver, BattlePlayer user, int amount, List<EffectEntry> log) {
        receiver.setBuff(Math.max(receiver.buff(), amount));
        receiver.setBuffTurnsLeft(receiver == user ? BUFF_TURNS_FROM_SELF : BUFF_TURNS_FROM_OTHER);
        log.add(new EffectEntry(receiver.nickname(), "BUFF", amount));
    }

    private static void loseHp(BattlePlayer user, int amount, List<EffectEntry> log) {
        int before = user.hp();
        user.setHp(before - amount);
        addIfChanged(log, user.nickname(), "LOSE_HP", before - user.hp());
    }

    private static void addIfChanged(List<EffectEntry> log, String target, String kind, int amount) {
        if (amount > 0) {
            log.add(new EffectEntry(target, kind, amount));
        }
    }
}
