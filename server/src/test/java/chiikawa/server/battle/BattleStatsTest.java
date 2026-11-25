package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class BattleStatsTest {
    Battle battle(CardKind kind, RunStatistics stats) {
        var cards = IntStream.range(1, 11).mapToObj(i -> new Card("c" + i, kind)).toList();
        var battle = new Battle(List.of(new Seat("가", Character.CHIIKAWA, 30, 30, cards, true)),
                MonsterKind.GOBLIN, new Random(1), stats);
        battle.start();
        return battle;
    }
    void play(Battle b) {
        var card = b.player("가").pile().hand().getFirst();
        assertInstanceOf(BattleResult.Accepted.class, b.play("가", card.id(),
                card.card().target() == chiikawa.common.model.TargetKind.ALLY ? "가" : null));
    }
    @Test void actualHpExcludesShieldAndOverkillAndRejectedCard() {
        var stats = new RunStatistics(List.of("가"));
        var b = battle(CardKind.KONG, stats);
        b.monster().setHp(2); b.monster().setShield(1);
        assertInstanceOf(BattleResult.Rejected.class, b.play("가", "absent", null));
        play(b);
        var row = stats.snapshot().players().getFirst();
        assertEquals(2, row.damage()); assertEquals(1, row.cards());
        assertEquals(0, row.blocked());
    }
    @Test void selfShieldAndActualMonsterBlock() {
        var stats = new RunStatistics(List.of("가"));
        var b = battle(CardKind.GUARD, stats); play(b);
        int shield = b.player("가").shield();
        assertTrue(shield > 0); b.endTurn("가");
        var row = stats.snapshot().players().getFirst();
        assertEquals(shield, row.shield()); assertTrue(row.blocked() > 0);
        assertTrue(row.blocked() <= shield);
    }
    @Test void downsCountOnceAndLeaveDoesNotCountAsDown() {
        var stats = new RunStatistics(List.of("가"));
        var b = battle(CardKind.GUARD, stats); b.player("가").setHp(1);
        b.endTurn("가");
        assertEquals(1, stats.snapshot().players().getFirst().downs());
        b.leave("가"); assertEquals(1, stats.snapshot().players().getFirst().downs());
        var fresh = new RunStatistics(List.of("가"));
        var other = battle(CardKind.GUARD, fresh); other.leave("가");
        assertEquals(0, fresh.snapshot().players().getFirst().downs());
    }
    @Test void healingCountsActualHpOnlyAndFullHpAddsZero() {
        var stats = new RunStatistics(List.of("가"));
        var b = battle(CardKind.CHEER, stats); b.player("가").setHp(29);
        play(b); play(b);
        var row = stats.snapshot().players().getFirst();
        assertEquals(1, row.healing()); assertEquals(2, row.cards());
    }
    @Test void selfDamageDownIsCountedAndMultihitUsesActualHp() {
        var stats = new RunStatistics(List.of("가"));
        var b = battle(CardKind.URA, stats); b.player("가").setHp(1); play(b);
        assertEquals(1, stats.snapshot().players().getFirst().downs());
        assertEquals(0, stats.snapshot().players().getFirst().damage());
        var otherStats = new RunStatistics(List.of("가"));
        var other = battle(CardKind.FLURRY, otherStats);
        other.monster().setHp(5); other.monster().setShield(3); play(other);
        assertEquals(5, otherStats.snapshot().players().getFirst().damage());
    }
    @Test void allAllyShieldAndHealBelongToCardUser() {
        var stats = new RunStatistics(List.of("가", "나"));
        var shieldDeck = IntStream.range(1, 11).mapToObj(i -> new Card("a" + i, CardKind.GUARD_ALL)).toList();
        var healDeck = IntStream.range(1, 11).mapToObj(i -> new Card("b" + i, CardKind.CHEER_SONG)).toList();
        var b = new Battle(List.of(new Seat("가", Character.CHIIKAWA, 29, 30, shieldDeck, true),
                new Seat("나", Character.HACHIWARE, 28, 30, healDeck, true)), MonsterKind.GOBLIN, new Random(1), stats);
        b.start(); play(b); b.endTurn("가");
        assertInstanceOf(BattleResult.Accepted.class, b.play("나", b.player("나").pile().hand().getFirst().id(), null));
        var rows = stats.snapshot().players();
        assertEquals(10, rows.getFirst().shield()); assertEquals(0, rows.get(1).shield());
        assertEquals(0, rows.getFirst().healing()); assertEquals(3, rows.get(1).healing());
    }
}
