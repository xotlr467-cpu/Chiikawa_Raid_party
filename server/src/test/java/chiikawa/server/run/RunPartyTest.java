package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.accepted;
import static chiikawa.server.run.RunFixtures.last;
import static chiikawa.server.run.RunFixtures.run;
import static chiikawa.server.run.RunFixtures.win;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RunEntries.MemberState;
import chiikawa.common.protocol.RunEntries.PartyMember;
import chiikawa.server.battle.BattleTestAccess;
import chiikawa.server.run.RunResult.Outgoing;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 013: 투표 단계 RUN_STATE의 동료 HP는 판(RunPlayer)의 값 그대로다. 지도는 RunFixtures.MAP. */
class RunPartyTest {

    private static List<PartyMember> party(Message state) {
        return PartyMember.decodeList(state.field(Message.PARTY).orElseThrow());
    }

    @Test
    void 첫_지도부터_모두_최대_HP이다() {
        Run run = run("가", "나", "다");
        Message first = last(accepted(run.start()), MessageType.RUN_STATE);
        assertEquals(List.of(new PartyMember("가", 30, 30, MemberState.ACTIVE),
                new PartyMember("나", 30, 30, MemberState.ACTIVE),
                new PartyMember("다", 30, 30, MemberState.ACTIVE)), party(first));
        // 표가 바뀌어도 같은 값이 계속 온다.
        assertEquals(party(first), party(last(accepted(run.vote("가", "1-1")), MessageType.RUN_STATE)));
    }

    @Test
    void 투표_밖의_단계는_예전과_같은_줄이다() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-1");
        assertEquals(RunPhase.BATTLE, run.phase());
        assertFalse(run.snapshot(0).field(Message.PARTY).isPresent());
        RunFixtures.winBattle(run);
        assertEquals(RunPhase.REWARD, run.phase());
        assertFalse(run.snapshot(0).field(Message.PARTY).isPresent());
    }

    @Test
    void 전투로_깎인_HP가_다음_지도에_보인다() {
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-2");
        run.vote("나", "1-2");
        BattleTestAccess.setPlayerHp(run.battle(), "가", 7);
        BattleTestAccess.setPlayerHp(run.battle(), "나", 23);
        List<Outgoing> out = win(run); // 1-2 승리 → 보상 건너뜀 → 2층 투표
        assertEquals(RunPhase.VOTE, run.phase());
        assertEquals(List.of(new PartyMember("가", 7, 30, MemberState.ACTIVE),
                new PartyMember("나", 23, 30, MemberState.ACTIVE)), party(last(out, MessageType.RUN_STATE)));
    }

    @Test
    void 휴식_뒤_지도의_HP는_회복_기록과_같다() {
        // 1-2 → 2-1 휴식(30%, 내림) → 3-1 전투 → 4층 투표 지도
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-2");
        run.vote("나", "1-2");
        BattleTestAccess.setPlayerHp(run.battle(), "가", 10);
        BattleTestAccess.setPlayerHp(run.battle(), "나", 28);
        win(run);
        run.vote("가", "2-1");
        List<Outgoing> rest = accepted(run.vote("나", "2-1"));
        assertEquals(RunPhase.BATTLE, run.phase()); // 휴식 뒤 3-1 하나라 바로 전투
        List<String> heals = rest.stream().map(Outgoing::message)
                .filter(message -> message.type() == MessageType.RUN_LOG
                        && message.field(Message.EVENT).orElseThrow().equals("HEAL"))
                .map(message -> message.field(Message.VALUE).orElseThrow()).toList();
        assertEquals(List.of("9", "2"), heals); // 30 × 30% = 9, 28 → 30
        List<Outgoing> next = win(run);
        assertEquals(RunPhase.VOTE, run.phase());
        assertEquals(List.of(new PartyMember("가", 19, 30, MemberState.ACTIVE),
                new PartyMember("나", 30, 30, MemberState.ACTIVE)), party(last(next, MessageType.RUN_STATE)));
    }

    @Test
    void 쓰러졌다_살아난_사람은_되살린_HP로_보인다() {
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-2");
        run.vote("나", "1-2");
        BattleTestAccess.setPlayerHp(run.battle(), "나", 0);
        run.battle().endTurn("가");
        List<Outgoing> out = win(run);
        assertEquals(List.of(new PartyMember("가", 30, 30, MemberState.ACTIVE),
                new PartyMember("나", 6, 30, MemberState.ACTIVE)), party(last(out, MessageType.RUN_STATE)));
    }

    @Test
    void 끊긴_사람은_마지막_HP와_함께_끊김으로_보인다() {
        Run run = run("가", "나");
        run.start();
        Message state = last(accepted(run.leave("나")), MessageType.RUN_STATE);
        assertEquals(List.of(new PartyMember("가", 30, 30, MemberState.ACTIVE),
                new PartyMember("나", 30, 30, MemberState.LEFT)), party(state));
    }

    @Test
    void 전투_중에_끊긴_사람도_다음_지도에서_끊김이다() {
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-2");
        run.vote("나", "1-2");
        BattleTestAccess.setPlayerHp(run.battle(), "나", 11);
        run.leave("나");
        List<Outgoing> out = win(run);
        assertEquals(RunPhase.VOTE, run.phase());
        assertEquals(new PartyMember("나", 11, 30, MemberState.LEFT), party(last(out, MessageType.RUN_STATE)).get(1));
    }
}
