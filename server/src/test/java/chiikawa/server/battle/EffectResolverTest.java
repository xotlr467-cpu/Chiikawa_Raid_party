package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EffectResolverTest {

    private static final String M = "@MONSTER";

    private BattlePlayer user;
    private BattlePlayer ally;
    private Monster monster;

    private static BattlePlayer player(String nickname, Character character) {
        return new BattlePlayer(nickname, character, new CardPile(List.of(), new Random(1)));
    }

    private static EffectEntry effect(String target, String kind, int amount) {
        return new EffectEntry(target, kind, amount);
    }

    @BeforeEach
    void setUp() {
        user = player("태식", Character.USAGI);
        ally = player("지용", Character.CHIIKAWA);
        monster = Monster.forPlayers(2);
    }

    private List<EffectEntry> onMonster(CardKind kind) {
        return EffectResolver.resolve(kind, user, List.of(), monster);
    }

    private List<EffectEntry> onAllies(CardKind kind, BattlePlayer... targets) {
        return EffectResolver.resolve(kind, user, List.of(targets), monster);
    }

    // ---- 공격 카드 ----

    @Test
    void kongHitsFive() {
        assertEquals(List.of(effect(M, "DAMAGE", 5)), onMonster(CardKind.KONG));
        assertEquals(80, monster.hp());
    }

    @Test
    void hitHitsSix() {
        assertEquals(List.of(effect(M, "DAMAGE", 6)), onMonster(CardKind.HIT));
        assertEquals(79, monster.hp());
    }

    @Test
    void scratchHitsSix() {
        assertEquals(List.of(effect(M, "DAMAGE", 6)), onMonster(CardKind.SCRATCH));
        assertEquals(79, monster.hp());
    }

    @Test
    void comboRecordsEachHit() {
        assertEquals(List.of(effect(M, "DAMAGE", 3), effect(M, "DAMAGE", 3)), onMonster(CardKind.COMBO));
        assertEquals(79, monster.hp());
    }

    @Test
    void flurryRecordsEachHit() {
        assertEquals(List.of(effect(M, "DAMAGE", 4), effect(M, "DAMAGE", 4), effect(M, "DAMAGE", 4)),
                onMonster(CardKind.FLURRY));
        assertEquals(73, monster.hp());
    }

    @Test
    void halfHalfHitsThenShieldsUser() {
        assertEquals(List.of(effect(M, "DAMAGE", 7), effect("태식", "SHIELD", 6)), onMonster(CardKind.HALF_HALF));
        assertEquals(78, monster.hp());
        assertEquals(6, user.shield());
    }

    // ---- 보호막 ----

    @Test
    void shieldAbsorbsDamageFirst() {
        monster.setShield(2);

        assertEquals(List.of(effect(M, "BLOCKED", 2), effect(M, "DAMAGE", 3)), onMonster(CardKind.KONG));

        assertEquals(0, monster.shield());
        assertEquals(82, monster.hp());
    }

    @Test
    void shieldLargerThanDamageTakesWholeHit() {
        monster.setShield(10);

        assertEquals(List.of(effect(M, "BLOCKED", 5)), onMonster(CardKind.KONG));

        assertEquals(5, monster.shield());
        assertEquals(85, monster.hp());
    }

    @Test
    void eachHitGoesThroughShieldSeparately() {
        monster.setShield(4);

        assertEquals(List.of(effect(M, "BLOCKED", 3), effect(M, "BLOCKED", 1), effect(M, "DAMAGE", 2)),
                onMonster(CardKind.COMBO));

        assertEquals(83, monster.hp());
    }

    // ---- 여러 번 피해 도중 HP 0 ----

    @Test
    void remainingHitsAreDroppedWhenMonsterReachesZero() {
        monster.setHp(4);

        assertEquals(List.of(effect(M, "DAMAGE", 4)), onMonster(CardKind.FLURRY));

        assertEquals(0, monster.hp());
    }

    @Test
    void damageRecordsOnlyHpActuallyLost() {
        monster.setHp(2);

        assertEquals(List.of(effect(M, "DAMAGE", 2)), onMonster(CardKind.COMBO));
    }

    // ---- 강화 ----

    @Test
    void buffAddsToEveryHitThenDisappears() {
        user.setBuff(3);
        user.setBuffTurnsLeft(1);

        assertEquals(List.of(effect(M, "DAMAGE", 6), effect(M, "DAMAGE", 6)), onMonster(CardKind.COMBO));

        assertEquals(0, user.buff());
        assertEquals(0, user.buffTurnsLeft());
    }

    @Test
    void nonAttackCardKeepsBuff() {
        user.setBuff(3);
        user.setBuffTurnsLeft(1);

        onAllies(CardKind.DODGE, user);

        assertEquals(3, user.buff());
        assertEquals(1, user.buffTurnsLeft());
    }

    @Test
    void buffFromOtherPlayerLastsOneTurnEnd() {
        assertEquals(List.of(effect("지용", "BUFF", 3)), onAllies(CardKind.BOOST, ally));

        assertEquals(3, ally.buff());
        assertEquals(1, ally.buffTurnsLeft());
    }

    @Test
    void buffOnSelfLastsTwoTurnEnds() {
        assertEquals(List.of(effect("태식", "BUFF", 3)), onAllies(CardKind.BOOST, user));

        assertEquals(3, user.buff());
        assertEquals(2, user.buffTurnsLeft());
    }

    @Test
    void largerExistingBuffIsKept() {
        ally.setBuff(5);

        onAllies(CardKind.BOOST, ally);

        assertEquals(5, ally.buff());
    }

    // ---- 아군 카드 ----

    @Test
    void guardShieldsChosenAlly() {
        assertEquals(List.of(effect("지용", "SHIELD", 6)), onAllies(CardKind.GUARD, ally));
        assertEquals(6, ally.shield());
    }

    @Test
    void shieldStacks() {
        onAllies(CardKind.GUARD, ally);
        onAllies(CardKind.GUARD, ally);

        assertEquals(12, ally.shield());
    }

    @Test
    void guardAllShieldsEveryTarget() {
        assertEquals(List.of(effect("태식", "SHIELD", 5), effect("지용", "SHIELD", 5)),
                onAllies(CardKind.GUARD_ALL, user, ally));
        assertEquals(5, user.shield());
        assertEquals(5, ally.shield());
    }

    @Test
    void cheerHeals() {
        ally.setHp(30);

        assertEquals(List.of(effect("지용", "HEAL", 2)), onAllies(CardKind.CHEER, ally));

        assertEquals(32, ally.hp());
    }

    @Test
    void healRecordsOnlyHpActuallyGained() {
        ally.setHp(39);

        assertEquals(List.of(effect("지용", "HEAL", 1)), onAllies(CardKind.CHEER, ally));

        assertEquals(40, ally.hp());
    }

    @Test
    void healAtFullHpRecordsNothing() {
        assertEquals(List.of(), onAllies(CardKind.CHEER, ally));
    }

    // ---- 자기 자신 카드 ----

    @Test
    void crouchShieldsUser() {
        assertEquals(List.of(effect("태식", "SHIELD", 5)), onAllies(CardKind.CROUCH, user));
        assertEquals(5, user.shield());
    }

    @Test
    void dodgeShieldsUser() {
        assertEquals(List.of(effect("태식", "SHIELD", 6)), onAllies(CardKind.DODGE, user));
        assertEquals(6, user.shield());
    }

    @Test
    void uraGivesEnergyThenLosesHpIgnoringShield() {
        user.setEnergy(1);
        user.setShield(5);

        assertEquals(List.of(effect("태식", "ENERGY", 1), effect("태식", "LOSE_HP", 1)), onAllies(CardKind.URA, user));

        assertEquals(2, user.energy());
        assertEquals(29, user.hp());
        assertEquals(5, user.shield());
    }

    @Test
    void uraDoesNotGoBelowZeroHp() {
        user.setHp(1);

        assertEquals(List.of(effect("태식", "ENERGY", 1), effect("태식", "LOSE_HP", 1)), onAllies(CardKind.URA, user));

        assertEquals(0, user.hp());
    }

    // ---- SC-004 ----

    @Test
    void sameSituationGivesSameResult() {
        Monster other = Monster.forPlayers(2);

        assertEquals(EffectResolver.resolve(CardKind.FLURRY, user, List.of(), monster),
                EffectResolver.resolve(CardKind.FLURRY, user, List.of(), other));
        assertEquals(monster.hp(), other.hp());
    }
}
