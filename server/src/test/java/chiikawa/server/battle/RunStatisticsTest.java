package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunStatisticsTest {
    @Test void zeroHasNoLeadersAndTiesPreferOriginalOrderIncludingLeft() {
        var stats = new RunStatistics(List.of("가", "나", "다"));
        assertEquals(0, stats.snapshot().damageLeader());
        assertEquals(0, stats.snapshot().shieldLeader()); assertEquals(0, stats.snapshot().healLeader());
        stats.card("가", List.of(new EffectEntry("@MONSTER", "DAMAGE", 10)));
        stats.card("나", List.of(new EffectEntry("@MONSTER", "DAMAGE", 10), new EffectEntry("다", "SHIELD", 7)));
        stats.card("다", List.of(new EffectEntry("가", "HEAL", 3)));
        stats.leave("가");
        assertEquals(1, stats.snapshot().damageLeader()); assertEquals(2, stats.snapshot().shieldLeader());
        assertEquals(3, stats.snapshot().healLeader());
        assertTrue(stats.snapshot().players().getFirst().left());
        stats.card("가", List.of(new EffectEntry("@MONSTER", "DAMAGE", 100)));
        assertEquals(10, stats.snapshot().players().getFirst().damage());
    }
    @Test void saturatesInsteadOfOverflowAndSnapshotIsImmutable() {
        var stats = new RunStatistics(List.of("가"));
        stats.card("가", List.of(new EffectEntry("@MONSTER", "DAMAGE", Integer.MAX_VALUE)));
        var before = stats.snapshot();
        stats.card("가", List.of(new EffectEntry("@MONSTER", "DAMAGE", 10)));
        assertEquals(Integer.MAX_VALUE, stats.snapshot().players().getFirst().damage());
        assertEquals(1, before.players().getFirst().cards());
        assertThrows(UnsupportedOperationException.class, () -> before.players().clear());
    }
}

