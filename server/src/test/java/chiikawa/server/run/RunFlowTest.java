package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.accepted;
import static chiikawa.server.run.RunFixtures.field;
import static chiikawa.server.run.RunFixtures.last;
import static chiikawa.server.run.RunFixtures.rejected;
import static chiikawa.server.run.RunFixtures.run;
import static chiikawa.server.run.RunFixtures.types;
import static chiikawa.server.run.RunFixtures.win;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RunEntries.MemberState;
import chiikawa.common.protocol.RunEntries.PartyMember;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.server.battle.Battle;
import chiikawa.server.battle.BattleTestAccess;
import chiikawa.server.run.RunResult.Outgoing;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 판의 흐름: 시작, 칸 이동, 전투 이어가기, 끝 (US1). */
class RunFlowTest {

    private static Message runState(List<Outgoing> out) {
        return last(out, MessageType.RUN_STATE);
    }

    private static BattlePlayerEntry battlePlayer(List<Outgoing> out, String nickname) {
        return BattlePlayerEntry.decodeList(field(last(out, MessageType.BATTLE_STATE), Message.PLAYERS)).stream()
                .filter(player -> player.nickname().equals(nickname)).findFirst().orElseThrow();
    }

    @Test
    void 시작하면_지도와_1층_투표를_보낸다() {
        Run run = run("가", "나");
        var out = accepted(run.start());

        assertEquals(List.of(MessageType.RUN_MAP, MessageType.RUN_STATE), types(out));
        assertEquals(RunFixtures.MAP.toMessage(), out.get(0).message());
        assertEquals(Message.runState(RunPhase.VOTE, 0, "START", List.of(), List.of("1-1", "1-2"), List.of(),
                List.of(), Run.VOTE_LIMIT_MS, 0, List.of(
                        new PartyMember("가", 30, 30, MemberState.ACTIVE),
                        new PartyMember("나", 30, 30, MemberState.ACTIVE))), out.get(1).message());
        assertTrue(out.stream().allMatch(Outgoing::toAll));
        assertThrows(IllegalStateException.class, run::start);
    }

    @Test
    void 전투_칸에_가면_이동_손패_전투_상태_판_상태_순서로_보낸다() {
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-2");
        var out = accepted(run.vote("나", "1-2"));

        assertEquals(List.of(MessageType.RUN_LOG, MessageType.HAND, MessageType.BATTLE_STATE, MessageType.RUN_STATE),
                types(out));
        assertEquals(Message.runLog(chiikawa.common.protocol.RunEntries.LogEvent.MOVE, "1-2", "BATTLE"),
                out.get(0).message());
        assertEquals("가", out.get(1).to());
        assertEquals("CHIMERA", field(out.get(2).message(), Message.MONSTER_KIND));
        Message state = out.get(3).message();
        assertEquals("BATTLE", field(state, Message.PHASE));
        assertEquals("1", field(state, Message.FLOOR));
        assertEquals("1-2", field(state, Message.PATH));
        assertEquals("", field(state, Message.OPTIONS));
        assertEquals("0", field(state, Message.TIME_LEFT_MS));
        assertEquals(Battle.TURN_LIMIT_MS, run.timerLimitMs());
    }

    @Test
    void 이기면_다음_층을_고르고_하나뿐이면_투표_없이_간다() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-1");
        var out = win(run);

        assertTrue(types(out).contains(MessageType.BATTLE_END));
        // 1-1 → 2-1(휴식, 아직은 지나가기만) → 3-1 중간보스
        List<Message> moves = out.stream().map(Outgoing::message)
                .filter(message -> message.type() == MessageType.RUN_LOG && field(message, Message.EVENT).equals("MOVE")).toList();
        assertEquals(List.of("2-1", "3-1"), moves.stream().map(message -> field(message, Message.TARGET)).toList());
        assertEquals("DEKATSUYO", field(last(out, MessageType.BATTLE_STATE), Message.MONSTER_KIND));
        Message state = runState(out);
        assertEquals("BATTLE", field(state, Message.PHASE));
        assertEquals("3", field(state, Message.FLOOR));
        assertEquals("1-1,2-1,3-1", field(state, Message.PATH));
    }

    @Test
    void 갈림길이면_이어진_칸으로_투표를_연다() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-2");
        Message state = runState(win(run));

        assertEquals("VOTE", field(state, Message.PHASE));
        assertEquals("2-1,2-2", field(state, Message.OPTIONS));
        assertEquals(String.valueOf(Run.VOTE_LIMIT_MS), field(state, Message.TIME_LEFT_MS));
        assertEquals(RejectCode.NODE_INVALID, rejected(run.vote("가", "1-1")));
    }

    @Test
    void HP는_다음_전투로_이어지고_보호막_강화는_0이다() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-2");
        BattleTestAccess.setPlayerHp(run.battle(), "가", 13);
        win(run);
        var out = accepted(run.vote("가", "2-2")); // 휴식 칸을 거치지 않고 바로 다음 전투

        BattlePlayerEntry me = battlePlayer(out, "가");
        assertEquals(13, me.hp());
        assertEquals(0, me.shield());
        assertEquals(0, me.buff());
        assertEquals(13, run.player("가").hp());
    }

    @Test
    void 최종보스를_이기면_최종_승리() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-1");
        win(run);
        var out = win(run);
        assertEquals("4-1,4-2", field(runState(out), Message.OPTIONS));
        run.vote("가", "4-1");
        out = win(run);
        assertEquals("ANOKO", field(last(out, MessageType.BATTLE_STATE), Message.MONSTER_KIND));
        out = win(run);

        assertEquals(RunPhase.VICTORY, run.phase());
        Message state = runState(out);
        assertEquals("VICTORY", field(state, Message.PHASE));
        assertEquals("5", field(state, Message.FLOOR));
        assertEquals("1-1,2-1,3-1,4-1,5-1", field(state, Message.PATH));
        assertEquals("4", field(state, Message.TOTAL_ROUNDS));
        assertEquals(0, run.timerLimitMs());
        assertTrue(accepted(run.leave("가")).isEmpty());
    }

    @Test
    void 모두_쓰러지면_그_층에서_패배() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-1");
        BattleTestAccess.setPlayerHp(run.battle(), "가", 1);
        var out = accepted(run.endTurn("가"));

        assertEquals(RunPhase.DEFEAT, run.phase());
        Message state = runState(out);
        assertEquals("DEFEAT", field(state, Message.PHASE));
        assertEquals("1", field(state, Message.FLOOR));
        assertEquals("1", field(state, Message.TOTAL_ROUNDS));
        assertTrue(types(out).indexOf(MessageType.BATTLE_END) < types(out).lastIndexOf(MessageType.RUN_STATE));
    }

    @Test
    void 전투가_아닐_때_카드와_턴_종료는_거절한다() {
        Run run = run("가");
        run.start();
        assertEquals(RejectCode.NOT_IN_BATTLE, rejected(run.play("가", "c1", null)));
        assertEquals(RejectCode.NOT_IN_BATTLE, rejected(run.endTurn("가")));
        assertEquals(RejectCode.NOT_CHOOSING, rejected(run.choose("가", "r1")));
    }

    @Test
    void 전투_안의_거절은_그대로_돌려준다() {
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-1");
        run.vote("나", "1-1");
        assertEquals(RejectCode.NOT_YOUR_TURN, rejected(run.endTurn("나")));
        assertEquals(RejectCode.NOT_VOTING, rejected(run.vote("가", "1-2")));
    }

    @Test
    void 끊긴_사람은_다음_전투에서도_LEFT이고_투표하지_않는다() {
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-2");
        run.vote("나", "1-2");
        run.leave("나");
        var out = win(run);
        assertEquals("VOTE", field(runState(out), Message.PHASE));
        out = accepted(run.vote("가", "2-2"));

        assertEquals("LEFT", battlePlayer(out, "나").state());
        assertEquals(RunPhase.BATTLE, run.phase());
    }

    @Test
    void 투표_중에_모두_끊기면_패배() {
        Run run = run("가", "나");
        run.start();
        run.leave("가");
        var out = accepted(run.leave("나"));
        assertEquals(RunPhase.DEFEAT, run.phase());
        assertEquals("DEFEAT", field(runState(out), Message.PHASE));
    }

    @Test
    void 전투_중에_모두_끊기면_패배() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-1");
        accepted(run.leave("가"));
        assertEquals(RunPhase.DEFEAT, run.phase());
    }

    @Test
    void 차례가_바뀌거나_단계가_바뀌면_마감_번호가_바뀐다() {
        Run run = run("가", "나");
        run.start();
        long voting = run.timerSeq();
        run.vote("가", "1-1");
        assertEquals(voting, run.timerSeq());
        run.vote("나", "1-1");
        long firstTurn = run.timerSeq();
        assertNotEquals(voting, firstTurn);
        run.endTurn("가");
        assertNotEquals(firstTurn, run.timerSeq());
        assertTrue(accepted(run.timeout(firstTurn)).isEmpty());
        var out = accepted(run.timeout(run.timerSeq()));
        assertTrue(types(out).contains(MessageType.BATTLE_LOG));
    }

    @Test
    void 총_라운드는_지난_전투와_지금_전투의_합이다() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-1");
        run.endTurn("가");
        assertEquals(2, run.totalRounds());
        win(run);
        assertEquals(3, run.totalRounds());
        assertEquals("3", field(run.snapshot(0), Message.TOTAL_ROUNDS));
    }

    @Test
    void 지도는_판_도중_바뀌지_않는다() {
        Run run = run("가");
        List<MapNode> before = run.map().nodes();
        run.start();
        run.vote("가", "1-1");
        win(run);
        assertEquals(before, run.map().nodes());
        assertFalse(run.phase().isOver());
    }
}
