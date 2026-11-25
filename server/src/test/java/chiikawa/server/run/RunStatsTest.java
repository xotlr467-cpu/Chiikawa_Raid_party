package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.ResultStats;
import chiikawa.server.battle.BattleTestAccess;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunStatsTest {
    @Test void accumulatesBattlesAndSendsOnceBeforeFinalState() {
        Run run = run("가"); run.start(); run.vote("가", "1-1");
        var first = win(run);
        assertFalse(types(first).contains(MessageType.RUN_STATS));
        win(run); // 중간보스 → 4층 투표
        run.vote("가", "4-1"); win(run);
        var end = win(run); // 최종보스
        assertEquals(RunPhase.VICTORY, run.phase());
        var stats = ResultStats.fromMessage(last(end, MessageType.RUN_STATS));
        assertEquals(4, stats.players().getFirst().damage());
        assertEquals(4, stats.players().getFirst().cards());
        assertEquals(0, stats.players().getFirst().healing()); // 휴식 회복 제외
        assertEquals(List.of(MessageType.RUN_STATS, MessageType.RUN_STATE), types(end).subList(end.size() - 2, end.size()));
        assertEquals(1, types(end).stream().filter(t -> t == MessageType.RUN_STATS).count());
        assertTrue(accepted(run.timeout(run.timerSeq())).isEmpty());
    }
    @Test void keepsDepartedPlayerAndFreshRunStartsAtZero() {
        Run run = run("가", "나"); run.start(); run.vote("가", "1-1"); run.vote("나", "1-1");
        run.play("가", BattleTestAccess.attackCard(run.battle(), "가"), null);
        run.leave("가");
        win(run); win(run); run.vote("나", "4-1"); win(run);
        var stats = ResultStats.fromMessage(last(win(run), MessageType.RUN_STATS));
        assertEquals(2, stats.players().size());
        assertTrue(stats.players().getFirst().left());
        assertTrue(stats.players().getFirst().damage() > 0);
        assertEquals(1, stats.players().getFirst().cards());
        assertEquals(0, stats.players().getFirst().downs());
        Run fresh = run("가"); fresh.start(); fresh.vote("가", "1-1");
        List<RunResult.Outgoing> end = List.of();
        for (int i = 0; i < 40 && !fresh.phase().isOver(); i++) end = accepted(fresh.endTurn("가"));
        // 새 판에서 카드 한 장도 안 썼다.
        assertEquals(RunPhase.DEFEAT, fresh.phase());
        var freshRow = ResultStats.fromMessage(last(end, MessageType.RUN_STATS)).players().getFirst();
        assertEquals(0, freshRow.cards()); assertEquals(0, freshRow.damage());
    }
    @Test void noBattleAllLeaveStillSendsStatsBeforeDefeat() {
        Run run = run("가"); run.start();
        var out = accepted(run.leave("가"));
        assertEquals(List.of(MessageType.RUN_STATS, MessageType.RUN_STATE), types(out));
        var row = ResultStats.fromMessage(out.getFirst().message()).players().getFirst();
        assertTrue(row.left()); assertEquals(0, row.cards()); assertEquals(0, row.downs());
    }
    @Test void revivedPlayerCanGoDownAgainAcrossBattlesWithoutCountingRevivalAsHealing() {
        Run run = run("가", "나"); run.start(); run.vote("가", "1-1"); run.vote("나", "1-1");
        BattleTestAccess.setPlayerHp(run.battle(), "나", 0); win(run);
        assertTrue(run.player("나").hp() > 0);
        BattleTestAccess.setPlayerHp(run.battle(), "나", 0); win(run);
        run.vote("가", "4-1"); run.vote("나", "4-1"); win(run);
        var stats = ResultStats.fromMessage(last(win(run), MessageType.RUN_STATS));
        assertEquals(2, stats.players().get(1).downs());
        assertEquals(0, stats.players().getFirst().healing()); assertEquals(0, stats.players().get(1).healing());
    }
}
