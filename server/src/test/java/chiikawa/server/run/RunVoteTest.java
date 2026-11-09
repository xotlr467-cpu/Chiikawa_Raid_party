package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.accepted;
import static chiikawa.server.run.RunFixtures.field;
import static chiikawa.server.run.RunFixtures.last;
import static chiikawa.server.run.RunFixtures.node;
import static chiikawa.server.run.RunFixtures.rejected;
import static chiikawa.server.run.RunFixtures.run;
import static chiikawa.server.run.RunFixtures.types;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RejectCode;
import java.util.List;
import org.junit.jupiter.api.Test;

/** FR-007, SC-003: 투표 결정 규칙. */
class RunVoteTest {

    @Test
    void 모두_같은_칸이면_바로_그_칸으로_간다() {
        Run run = run("가", "나");
        run.start();
        accepted(run.vote("가", "1-2"));
        assertEquals(RunPhase.VOTE, run.phase());
        var out = accepted(run.vote("나", "1-2"));
        assertEquals("1-2", node(run));
        assertEquals(MessageType.RUN_LOG, out.getFirst().message().type());
    }

    @Test
    void 투표가_바뀔_때마다_모두에게_현황을_보낸다() {
        Run run = run("가", "나");
        run.start();
        var out = accepted(run.vote("가", "1-1"));
        assertEquals(List.of(MessageType.RUN_STATE), types(out));
        assertTrue(out.getFirst().toAll());
        assertEquals("가:1-1", field(out.getFirst().message(), Message.VOTES));
        out = accepted(run.vote("가", "1-2"));
        assertEquals("가:1-2", field(out.getFirst().message(), Message.VOTES));
    }

    @Test
    void 가장_많은_표를_받은_칸으로_간다() {
        Run run = run("가", "나", "다");
        run.start();
        run.vote("가", "1-1");
        run.vote("나", "1-2");
        run.vote("다", "1-2");
        assertEquals("1-2", node(run));
    }

    @Test
    void 동점이면_P1의_칸으로_간다() {
        Run run = run("가", "나");
        run.start();
        run.vote("나", "1-1");
        run.vote("가", "1-2");
        assertEquals("1-2", node(run));
    }

    @Test
    void 동점인데_P1이_안_골랐으면_앞_칸으로_간다() {
        Run run = run("가", "나", "다");
        run.start();
        run.vote("나", "1-2");
        run.vote("다", "1-1");
        accepted(run.timeout(run.timerSeq()));
        assertEquals("1-1", node(run));
    }

    @Test
    void 아무도_안_골랐으면_첫_칸으로_간다() {
        Run run = run("가", "나");
        run.start();
        accepted(run.timeout(run.timerSeq()));
        assertEquals("1-1", node(run));
        assertEquals(RunPhase.BATTLE, run.phase());
    }

    @Test
    void 끊긴_사람의_표는_버린다() {
        Run run = run("가", "나", "다");
        run.start();
        run.vote("가", "1-1");
        run.vote("나", "1-2");
        var out = accepted(run.leave("나"));
        assertEquals(RunPhase.VOTE, run.phase());
        assertEquals("가:1-1", field(last(out, MessageType.RUN_STATE), Message.VOTES));
        run.vote("다", "1-2");
        assertEquals("1-1", node(run));
    }

    @Test
    void 남은_사람이_모두_투표했으면_끊기자마자_정한다() {
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-2");
        accepted(run.leave("나"));
        assertEquals("1-2", node(run));
    }

    @Test
    void P1이_끊기면_다음_사람이_P1이다() {
        Run run = run("가", "나", "다");
        run.start();
        run.vote("가", "1-1");
        run.leave("가");
        run.vote("다", "1-1");
        run.vote("나", "1-2");
        assertEquals("1-2", node(run));
    }

    @Test
    void 이어지지_않은_칸이나_투표_중이_아닐_때는_거절한다() {
        Run run = run("가");
        run.start();
        assertEquals(RejectCode.NODE_INVALID, rejected(run.vote("가", "2-1")));
        assertEquals(RejectCode.NODE_INVALID, rejected(run.vote("가", "9-9")));
        assertEquals(RejectCode.NODE_INVALID, rejected(run.vote("가", null)));
        run.vote("가", "1-1");
        assertEquals(RejectCode.NOT_VOTING, rejected(run.vote("가", "1-2")));
    }

    @Test
    void 지난_마감의_시간_초과는_무시한다() {
        Run run = run("가", "나");
        run.start();
        long seq = run.timerSeq();
        run.vote("가", "1-1");
        run.vote("나", "1-1");
        assertTrue(accepted(run.timeout(seq)).isEmpty());
        assertTrue(accepted(run.timeout(seq + 100)).isEmpty());
        assertEquals("1-1", node(run));
    }

    @Test
    void 투표_마감은_20초() {
        Run run = run("가");
        run.start();
        assertEquals(20000, run.timerLimitMs());
        assertEquals("20000", field(run.snapshot(20000), Message.TIME_LEFT_MS));
    }
}
