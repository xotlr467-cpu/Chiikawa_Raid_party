package chiikawa.client;

import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageType;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BattleViewTest {
    private final MessageCodec codec = new MessageCodec();
    private final AtomicLong clock = new AtomicLong();
    private final BattleView view = new BattleView(clock::get);
    private static final String STATE = "BATTLE_STATE round=1|turn=태식|timeLeftMs=60000|result=ONGOING"
            + "|monster=큰괴물:80:80:0:0:PUNCH"
            + "|players=태식:USAGI:30:30:0:0:3:5:5:0:ALIVE,지용:CHIIKAWA:40:40:0:0:0:0:10:0:ALIVE";

    @Test void serverSnapshotIsStoredWithoutChangingHealthOrTurnLocally() {
        view.accept(Message.welcome("태식"));
        view.accept(codec.decode(STATE));
        assertEquals("태식", view.nickname());
        assertEquals(1, view.round());
        assertEquals("태식", view.turn());
        assertEquals("ONGOING", view.result());
        assertEquals("큰괴물:80:80:0:0:PUNCH", view.monster().encode());
        assertEquals(2, view.players().size());
        assertEquals(30, view.players().getFirst().hp());
        assertEquals(3, view.players().getFirst().energy());
        assertTrue(view.isMyTurn());
        view.accept(Message.play("c1"));
        view.accept(Message.endTurn());
        assertEquals(30, view.players().getFirst().hp());
        assertEquals(3, view.players().getFirst().energy());
        assertEquals("태식", view.turn());
        assertThrows(UnsupportedOperationException.class, () -> view.players().clear());
    }

    @Test void remainingTimeCountsDownAndClampsWithoutAdvancingTurn() {
        clock.set(TimeUnit.SECONDS.toNanos(10));
        view.accept(Message.welcome("태식"));
        view.accept(codec.decode(STATE));
        assertEquals(60000, view.timeLeftMs());
        clock.addAndGet(TimeUnit.MILLISECONDS.toNanos(8123));
        assertEquals(51877, view.timeLeftMs());
        clock.addAndGet(TimeUnit.SECONDS.toNanos(60));
        assertEquals(0, view.timeLeftMs());
        assertTrue(view.isMyTurn()); // 차례 변경은 서버만 결정한다.
        assertEquals(1, view.round());
        view.accept(codec.decode(STATE.replace("60000", "5000")));
        assertEquals(5000, view.timeLeftMs());
    }

    @Test void turnIdentityAndMonsterZeroTimeComeOnlyFromServer() {
        assertFalse(view.isMyTurn());
        assertEquals(0, view.timeLeftMs());
        view.accept(Message.welcome("지용"));
        view.accept(codec.decode(STATE));
        assertFalse(view.isMyTurn());
        view.accept(codec.decode(STATE.replace("turn=태식", "turn=지용")));
        assertTrue(view.isMyTurn());
        view.accept(codec.decode(STATE.replace("turn=태식", "turn=@MONSTER").replace("60000", "0")));
        assertFalse(view.isMyTurn());
        assertEquals(0, view.timeLeftMs());
    }

    @Test void privateHandIsReplacedIncludingEmptyHandWithoutPredictingCardUse() {
        var cards = BattleEntries.HandCard.decodeList("c1:COMBO,c3:SCRATCH");
        view.accept(Message.hand(cards));
        assertEquals(cards, view.hand());
        view.accept(Message.play("c1"));
        assertEquals(cards, view.hand());
        assertThrows(UnsupportedOperationException.class, () -> view.hand().clear());
        view.accept(Message.hand(List.of()));
        assertEquals(List.of(), view.hand());
    }

    @Test void logRetainsOnlyTenNewestMessagesInServerOrderAndReturnsImmutableCopy() {
        for (int i = 0; i < 12; i++) {
            view.accept(Message.battleLog("태식", "COMBO",
                    List.of(new BattleEntries.EffectEntry("@MONSTER", "DAMAGE", i))));
        }
        var logs = view.logs();
        assertEquals(10, logs.size());
        assertEquals("@MONSTER:DAMAGE:2", logs.getFirst().field(Message.EFFECTS).orElseThrow());
        assertEquals("@MONSTER:DAMAGE:11", logs.getLast().field(Message.EFFECTS).orElseThrow());
        assertThrows(UnsupportedOperationException.class, logs::clear);
        view.accept(Message.battleLog("태식", "DOWN", List.of()));
        assertEquals("COMBO", logs.getLast().field(Message.ACTION).orElseThrow());
        assertEquals("DOWN", view.logs().getLast().field(Message.ACTION).orElseThrow());
    }

    @Test void battleEndPreservesFinalSnapshotAndStopsClockAndTurnIndicator() {
        view.accept(Message.welcome("태식"));
        view.accept(codec.decode(STATE));
        var players = view.players();
        for (String result : List.of("VICTORY", "DEFEAT")) {
            view.accept(Message.battleEnd(result));
            assertEquals(result, view.result());
            assertEquals("", view.turn());
            assertEquals(0, view.timeLeftMs());
            assertFalse(view.isMyTurn());
            assertEquals(players, view.players());
            assertEquals(80, view.monster().hp());
        }
    }

    @Test void malformedStateDoesNotPartiallyReplaceSnapshotOrResetClock() {
        view.accept(codec.decode(STATE));
        clock.addAndGet(TimeUnit.SECONDS.toNanos(1));
        for (String invalid : List.of(
                STATE.replace("players=", "unused="),
                STATE.replace("round=1", "round=no"),
                STATE.replace("round=1", "round=0"),
                STATE.replace("60000", "-1"),
                STATE.replace("ONGOING", "UNKNOWN"),
                STATE.replace("큰괴물:80:80:0:0:PUNCH", "invalid"),
                STATE.replace("players=태식", "players=bad:태식"))) {
            assertThrows(IllegalArgumentException.class, () -> view.accept(codec.decode(invalid)));
            assertEquals(1, view.round());
            assertEquals("태식", view.turn());
            assertEquals("ONGOING", view.result());
            assertEquals(80, view.monster().hp());
            assertEquals(2, view.players().size());
            assertEquals(59000, view.timeLeftMs());
        }
    }

    @Test void malformedHandLogAndResultPreservePreviouslyReceivedData() {
        view.accept(codec.decode(STATE));
        view.accept(Message.hand(BattleEntries.HandCard.decodeList("c1:COMBO")));
        view.accept(Message.battleLog("태식", "LEFT", List.of()));
        assertThrows(IllegalArgumentException.class, () -> view.accept(codec.decode("HAND cards=c1:UNKNOWN")));
        assertThrows(IllegalArgumentException.class, () -> view.accept(new Message(MessageType.HAND)));
        assertThrows(IllegalArgumentException.class, () -> view.accept(codec.decode("BATTLE_LOG actor=태식|action=COMBO|effects=x")));
        assertThrows(IllegalArgumentException.class, () -> view.accept(new Message(MessageType.BATTLE_LOG, Map.of("actor", "태식"))));
        assertThrows(IllegalArgumentException.class, () -> view.accept(Message.battleEnd("UNKNOWN")));
        assertEquals(1, view.hand().size());
        assertEquals(1, view.logs().size());
        assertEquals("ONGOING", view.result());
    }
}
