package chiikawa.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.RunEntries.ChoiceKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.LogEvent;
import chiikawa.common.protocol.RunEntries.MemberState;
import chiikawa.common.protocol.RunEntries.PartyMember;
import chiikawa.common.protocol.RunEntries.Vote;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RunViewTest {

    private final MessageCodec codec = new MessageCodec();
    private final AtomicLong now = new AtomicLong();
    private final RunView view = new RunView(now::get);

    @Test
    void 처음에는_시작_전이다() {
        assertEquals(Optional.empty(), view.phase());
        assertEquals("START", view.node());
        assertTrue(view.nodes().isEmpty());
        assertFalse(view.isOver());
        assertEquals(0, view.timeLeftMs());
    }

    @Test
    void 지도와_판_상태를_받은_그대로_보관한다() {
        view.accept(codec.decode(ConsoleRunTest.MAP));
        view.accept(codec.decode("RUN_STATE phase=VOTE|floor=1|node=1-2|path=1-2|options=2-1,2-2|votes=태식:2-1"
                + "|waiting=|timeLeftMs=17350|totalRounds=4"));

        assertEquals(8, view.nodes().size());
        assertEquals(9, view.edges().size());
        assertEquals(MonsterKind.CHIMERA, view.mapNode("1-2").orElseThrow().monster());
        assertEquals(Optional.of(RunPhase.VOTE), view.phase());
        assertEquals(1, view.floor());
        assertEquals("1-2", view.node());
        assertEquals(List.of("1-2"), view.path());
        assertEquals(List.of("2-1", "2-2"), view.options());
        assertEquals(List.of(new Vote("태식", "2-1")), view.votes());
        assertEquals(Optional.of("2-1"), view.voteOf("태식"));
        assertEquals(Optional.empty(), view.voteOf("지용"));
        assertEquals(4, view.totalRounds());
    }

    @Test
    void 남은_시간은_받은_때부터_줄어든다() {
        view.accept(codec.decode(ConsoleRunTest.VOTE));
        now.addAndGet(TimeUnit.MILLISECONDS.toNanos(1500));
        assertEquals(18500, view.timeLeftMs());
        now.addAndGet(TimeUnit.SECONDS.toNanos(30));
        assertEquals(0, view.timeLeftMs());
    }

    @Test
    void 선택지는_단계가_바뀌면_비운다() {
        view.accept(Message.runState(RunPhase.REWARD, 1, "1-1", List.of("1-1"), List.of(), List.of(),
                List.of("태식"), 30000, 3));
        view.accept(Message.choices(ChoiceKind.REWARD, List.of(new ChoiceOption("r1", CardRef.of(CardKind.KONG)))));
        assertEquals(Optional.of(ChoiceKind.REWARD), view.choiceKind());
        assertEquals(1, view.choices().size());
        assertEquals(List.of("태식"), view.waiting());

        view.accept(Message.runState(RunPhase.REWARD, 1, "1-1", List.of("1-1"), List.of(), List.of(),
                List.of(), 20000, 3));
        assertEquals(1, view.choices().size());

        view.accept(Message.runState(RunPhase.VOTE, 1, "1-1", List.of("1-1"), List.of("2-1"), List.of(),
                List.of(), 20000, 3));
        assertEquals(Optional.empty(), view.choiceKind());
        assertTrue(view.choices().isEmpty());
    }

    @Test
    void 이동_기록을_받으면_그_칸이_지금_위치이다() {
        view.accept(codec.decode(ConsoleRunTest.VOTE));
        view.accept(Message.runLog(LogEvent.MOVE, "1-2", "BATTLE"));
        assertEquals("1-2", view.node());
        assertEquals(1, view.floor());
        assertEquals(List.of(), view.path());
    }

    @Test
    void 판이_끝나면_끝난_것으로_보인다() {
        view.accept(Message.runState(RunPhase.DEFEAT, 3, "3-1", List.of("1-1", "2-1", "3-1"), List.of(), List.of(),
                List.of(), 0, 9));
        assertTrue(view.isOver());
        assertEquals(3, view.floor());
    }

    @Test
    void 판_기록은_최근_10개만_남긴다() {
        for (int i = 0; i < 12; i++) {
            view.accept(Message.runLog(LogEvent.HEAL, "태식", String.valueOf(i)));
        }
        assertEquals(10, view.logs().size());
        assertEquals("2", view.logs().getFirst().field(Message.VALUE).orElseThrow());
    }

    @Test
    void 동료_HP는_받은_그대로이고_없으면_모른다() {
        assertTrue(view.party().isEmpty());
        view.accept(codec.decode(ConsoleRunTest.VOTE + "|party=태식:19:30:ACTIVE,지용:4:28:LEFT"));
        assertEquals(List.of(new PartyMember("태식", 19, 30, MemberState.ACTIVE),
                new PartyMember("지용", 4, 28, MemberState.LEFT)), view.party().orElseThrow());
        // 항목이 없는 상태(예전 서버, 투표 밖 단계)는 이전 값을 남기지 않는다.
        view.accept(codec.decode(ConsoleRunTest.VOTE));
        assertTrue(view.party().isEmpty());
        // 잘못된 동료 값은 상태 전체를 바꾸지 않는다.
        view.accept(codec.decode(ConsoleRunTest.VOTE + "|party=태식:19:30:ACTIVE"));
        assertThrows(IllegalArgumentException.class, () -> view.accept(codec.decode(
                ConsoleRunTest.VOTE + "|party=태식:31:30:ACTIVE")));
        assertEquals(19, view.party().orElseThrow().getFirst().hp());
    }

    @Test
    void 잘못된_상태는_기존_값을_바꾸지_않는다() {
        view.accept(codec.decode(ConsoleRunTest.VOTE));
        assertThrows(IllegalArgumentException.class, () -> view.accept(codec.decode(
                "RUN_STATE phase=NOPE|floor=1|node=1-1|path=|options=|votes=|waiting=|timeLeftMs=0|totalRounds=0")));
        assertThrows(IllegalArgumentException.class, () -> view.accept(codec.decode("RUN_STATE phase=VOTE")));
        assertEquals(Optional.of(RunPhase.VOTE), view.phase());
        assertEquals(List.of("1-1", "1-2"), view.options());
    }
}
