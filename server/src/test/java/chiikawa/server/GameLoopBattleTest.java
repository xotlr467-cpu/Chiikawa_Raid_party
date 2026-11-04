package chiikawa.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RejectCode;
import chiikawa.server.GameLoopTest.FakeConnection;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GameLoopBattleTest {

    private static final long TURN_LIMIT_MS = 60000;

    private FakeTurnTimer timer;
    private GameLoop loop;

    @BeforeEach
    void setUp() {
        loop = new GameLoop(line -> { }, onTimeout -> {
            timer = new FakeTurnTimer(onTimeout);
            return timer;
        }, new Random(1));
    }

    private FakeConnection selected(String nickname, Character character) {
        FakeConnection connection = new FakeConnection();
        loop.handleMessage(connection, Message.hello(nickname));
        loop.handleMessage(connection, Message.select(character));
        return connection;
    }

    /** 혼자 준비하면 바로 1인 전투가 시작된다. */
    private FakeConnection ready(String nickname, Character character) {
        FakeConnection connection = selected(nickname, character);
        loop.handleMessage(connection, Message.ready());
        return connection;
    }

    private static String field(Message message, String key) {
        return message.field(key).orElseThrow();
    }

    private static void assertRejected(FakeConnection connection, MessageType request, RejectCode code) {
        Message last = connection.last();
        assertEquals(MessageType.REJECT, last.type());
        assertEquals(request.name(), field(last, Message.REQUEST));
        assertEquals(code.name(), field(last, Message.CODE));
    }

    /** 게임 스레드를 돌려 큐에 쌓인 작업을 모두 처리하고 멈춘다. */
    private void drainQueue() throws InterruptedException {
        loop.start();
        loop.stop();
    }

    @Test
    void gameStartIsFollowedByHandForFirstPlayerThenStateForAll() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        a.clear();
        b.clear();

        loop.handleMessage(b, Message.ready());

        assertEquals(List.of(MessageType.ROOM_STATE, MessageType.GAME_START, MessageType.HAND,
                MessageType.BATTLE_STATE), a.types());
        assertEquals(List.of(MessageType.ROOM_STATE, MessageType.GAME_START, MessageType.BATTLE_STATE), b.types());
        Message state = a.last();
        assertEquals("1", field(state, Message.ROUND));
        assertEquals("태식", field(state, Message.TURN));
        assertEquals(String.valueOf(TURN_LIMIT_MS), field(state, Message.TIME_LEFT_MS));
        assertEquals(state, b.last());
    }

    @Test
    void endTurnBeforeBattleIsRejected() {
        FakeConnection a = new FakeConnection();
        loop.handleMessage(a, Message.hello("태식"));

        loop.handleMessage(a, Message.endTurn());

        assertRejected(a, MessageType.END_TURN, RejectCode.NOT_IN_BATTLE);
    }

    @Test
    void endTurnWithoutJoiningIsRejected() {
        FakeConnection stranger = new FakeConnection();

        loop.handleMessage(stranger, Message.endTurn());

        assertRejected(stranger, MessageType.END_TURN, RejectCode.NOT_JOINED);
    }

    @Test
    void endTurnFromOtherPlayerOnlyRejectsThatPlayer() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        a.clear();
        b.clear();

        loop.handleMessage(b, Message.endTurn());

        assertRejected(b, MessageType.END_TURN, RejectCode.NOT_YOUR_TURN);
        assertTrue(a.sent.isEmpty());
    }

    @Test
    void endTurnSendsLogThenHandThenStateAndRestartsTimer() {
        FakeConnection a = ready("태식", Character.USAGI);
        a.clear();
        long firstSeq = timer.scheduledTurnSeq();
        assertEquals(TURN_LIMIT_MS, timer.scheduledDelayMs());

        loop.handleMessage(a, Message.endTurn());

        assertEquals(List.of(MessageType.BATTLE_LOG, MessageType.HAND, MessageType.BATTLE_STATE), a.types());
        assertEquals("2", field(a.last(), Message.ROUND));
        assertEquals(String.valueOf(TURN_LIMIT_MS), field(a.last(), Message.TIME_LEFT_MS));
        assertTrue(timer.scheduledTurnSeq() > firstSeq);
        assertEquals(TURN_LIMIT_MS, timer.scheduledDelayMs());
    }

    @Test
    void rejectedEndTurnKeepsTimer() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        long seq = timer.scheduledTurnSeq();

        loop.handleMessage(b, Message.endTurn());

        assertEquals(seq, timer.scheduledTurnSeq());
    }

    @Test
    void timeoutTellsEveryoneAndMovesToNextTurn() throws InterruptedException {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        a.clear();
        b.clear();

        timer.fire();
        drainQueue();

        for (FakeConnection connection : List.of(a, b)) {
            Message log = connection.sent.get(0);
            assertEquals(MessageType.BATTLE_LOG, log.type());
            assertEquals("태식", field(log, Message.ACTOR));
            assertEquals("TIMEOUT", field(log, Message.ACTION));
            assertEquals("지용", field(connection.last(), Message.TURN));
        }
    }

    @Test
    void oldTurnTimeoutIsIgnored() throws InterruptedException {
        FakeConnection a = ready("태식", Character.USAGI);
        long oldSeq = timer.scheduledTurnSeq();
        loop.handleMessage(a, Message.endTurn());
        a.clear();

        loop.submitTimeout(oldSeq);
        drainQueue();

        assertTrue(a.sent.isEmpty());
    }

    @Test
    void timeoutWithoutBattleIsIgnored() throws InterruptedException {
        FakeConnection a = new FakeConnection();
        loop.handleMessage(a, Message.hello("태식"));
        a.clear();

        loop.submitTimeout(1);
        drainQueue();

        assertTrue(a.sent.isEmpty());
    }

    @Test
    void battleIsDroppedWhenEveryoneLeaves() {
        FakeConnection a = ready("태식", Character.USAGI);
        long oldSeq = timer.scheduledTurnSeq();

        loop.handleDisconnect(a);

        assertNull(timer.scheduledTurnSeq());
        FakeConnection next = new FakeConnection();
        loop.handleMessage(next, Message.hello("지용"));
        next.clear();
        loop.handleTimeout(oldSeq);
        assertTrue(next.sent.isEmpty());
        loop.handleMessage(next, Message.endTurn());
        assertRejected(next, MessageType.END_TURN, RejectCode.NOT_IN_BATTLE);
    }

    @Test
    void newGameAfterEveryoneLeftStartsNewBattle() {
        FakeConnection a = ready("태식", Character.USAGI);
        loop.handleDisconnect(a);

        FakeConnection next = ready("지용", Character.CHIIKAWA);

        assertEquals("지용", field(next.last(), Message.TURN));
        assertEquals("1", field(next.last(), Message.ROUND));
    }

    private static List<HandCard> lastHand(FakeConnection connection) {
        for (int i = connection.sent.size() - 1; i >= 0; i--) {
            Message message = connection.sent.get(i);
            if (message.type() == MessageType.HAND) {
                return HandCard.decodeList(field(message, Message.CARDS));
            }
        }
        throw new AssertionError("HAND를 받지 못했다");
    }

    @Test
    void playWithoutJoiningIsRejected() {
        FakeConnection stranger = new FakeConnection();

        loop.handleMessage(stranger, Message.play("c1"));

        assertRejected(stranger, MessageType.PLAY, RejectCode.NOT_JOINED);
    }

    @Test
    void playBeforeBattleIsRejected() {
        FakeConnection a = new FakeConnection();
        loop.handleMessage(a, Message.hello("태식"));

        loop.handleMessage(a, Message.play("c1"));

        assertRejected(a, MessageType.PLAY, RejectCode.NOT_IN_BATTLE);
    }

    @Test
    void playWithoutCardIsBadFormat() {
        FakeConnection a = ready("태식", Character.USAGI);

        loop.handleMessage(a, new Message(MessageType.PLAY));

        assertRejected(a, MessageType.PLAY, RejectCode.BAD_FORMAT);
    }

    @Test
    void playSendsLogThenOwnHandThenStateToEveryone() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        HandCard card = lastHand(a).stream()
                .filter(c -> c.kind().target() == chiikawa.common.model.TargetKind.MONSTER
                        || c.kind().target() == chiikawa.common.model.TargetKind.SELF)
                .findFirst().orElseThrow();
        a.clear();
        b.clear();

        loop.handleMessage(a, Message.play(card.id()));

        assertEquals(List.of(MessageType.BATTLE_LOG, MessageType.HAND, MessageType.BATTLE_STATE), a.types());
        assertEquals(List.of(MessageType.BATTLE_LOG, MessageType.BATTLE_STATE), b.types());
        assertEquals(a.sent.get(0), b.sent.get(0));
        assertEquals(a.last(), b.last());
        assertEquals(4, lastHand(a).size());
    }

    @Test
    void playKeepsTimerAndReportsTimeLeftFromTurnStart() {
        FakeConnection a = ready("태식", Character.USAGI);
        long seq = timer.scheduledTurnSeq();
        HandCard card = lastHand(a).get(0);

        loop.handleMessage(a, Message.play(card.id()));

        assertEquals(seq, timer.scheduledTurnSeq());
        long left = Long.parseLong(field(a.last(), Message.TIME_LEFT_MS));
        assertTrue(left > 0 && left <= TURN_LIMIT_MS, "남은 시간: " + left);
    }

    @Test
    void rejectedPlayGoesOnlyToRequester() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        a.clear();
        b.clear();

        loop.handleMessage(b, Message.play("c1"));

        assertRejected(b, MessageType.PLAY, RejectCode.NOT_YOUR_TURN);
        assertTrue(a.sent.isEmpty());
    }

    @Test
    void handGoesOnlyToItsOwner() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        a.clear();
        b.clear();

        loop.handleMessage(a, Message.endTurn());

        assertTrue(lastHand(a).isEmpty());
        assertEquals(5, lastHand(b).size());
    }

    /** 혼자 턴만 넘기면 몬스터에게 져서 전투가 끝난다. */
    private void endTurnUntilBattleEnds(FakeConnection connection) {
        for (int i = 0; i < 50; i++) {
            loop.handleMessage(connection, Message.endTurn());
            if (connection.last().type() == MessageType.BATTLE_END) {
                return;
            }
        }
        throw new AssertionError("전투가 끝나지 않았다");
    }

    @Test
    void battleEndComesAfterStateAndCancelsTimer() {
        FakeConnection a = ready("태식", Character.USAGI);

        endTurnUntilBattleEnds(a);

        assertEquals(MessageType.BATTLE_STATE, a.sent.get(a.sent.size() - 2).type());
        assertEquals("DEFEAT", field(a.last(), Message.RESULT));
        assertEquals("", field(a.sent.get(a.sent.size() - 2), Message.TURN));
        assertEquals("0", field(a.sent.get(a.sent.size() - 2), Message.TIME_LEFT_MS));
        assertNull(timer.scheduledTurnSeq());
    }

    @Test
    void requestsAfterBattleEndAreRejected() {
        FakeConnection a = ready("태식", Character.USAGI);
        endTurnUntilBattleEnds(a);

        loop.handleMessage(a, Message.endTurn());
        assertRejected(a, MessageType.END_TURN, RejectCode.BATTLE_OVER);

        loop.handleMessage(a, Message.play("c1"));
        assertRejected(a, MessageType.PLAY, RejectCode.BATTLE_OVER);
    }

    @Test
    void disconnectSendsRoomStateFirstThenBattleMessages() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        a.clear();
        b.clear();

        loop.handleDisconnect(b);

        assertEquals(List.of(MessageType.ROOM_STATE, MessageType.BATTLE_LOG, MessageType.BATTLE_STATE), a.types());
        assertEquals("지용", field(a.sent.get(1), Message.ACTOR));
        assertEquals("LEFT", field(a.sent.get(1), Message.ACTION));
        assertTrue(b.sent.isEmpty());
    }

    @Test
    void disconnectOnOwnTurnMovesTurnAndRestartsTimer() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        long seq = timer.scheduledTurnSeq();
        b.clear();

        loop.handleDisconnect(a);

        assertEquals("지용", field(b.last(), Message.TURN));
        assertEquals(5, lastHand(b).size());
        assertTrue(timer.scheduledTurnSeq() > seq);
    }

    @Test
    void leaveMessageActsLikeDisconnect() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        a.clear();

        loop.handleMessage(b, Message.leave());

        assertEquals(List.of(MessageType.ROOM_STATE, MessageType.BATTLE_LOG, MessageType.BATTLE_STATE), a.types());
        assertTrue(b.closed);
    }

    @Test
    void remainingPlayerKeepsPlayingAfterOtherLeaves() {
        FakeConnection a = selected("태식", Character.USAGI);
        FakeConnection b = selected("지용", Character.CHIIKAWA);
        loop.handleMessage(a, Message.ready());
        loop.handleMessage(b, Message.ready());
        loop.handleDisconnect(b);
        a.clear();

        loop.handleMessage(a, Message.endTurn());

        assertEquals("2", field(a.last(), Message.ROUND));
        assertEquals("태식", field(a.last(), Message.TURN));
    }

    @Test
    void stopClosesTimer() throws InterruptedException {
        assertFalse(timer.isClosed());

        loop.stop();

        assertTrue(timer.isClosed());
    }
}
