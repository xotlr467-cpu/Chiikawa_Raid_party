package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 012: 창의 방장 시작 단추와 확인 창 결정. JavaFX 없이 GameSession·StartConfirm만 확인한다. */
class GameSessionStartTest {
    private final GameSessionTest.FakeOutbox outbox = new GameSessionTest.FakeOutbox();
    private final GameSession session = new GameSession(outbox);

    private static PlayerEntry ready(String nickname, Character character) {
        return new PlayerEntry(nickname, character, true);
    }

    private void lobby(String me, String leader, PlayerEntry... players) {
        if (session.room().nickname() == null) session.accept(Message.welcome(me));
        session.accept(Message.roomState("WAITING", List.of(players), leader));
    }

    private long starts() {
        return outbox.sent.stream().filter(message -> message.type() == MessageType.START).count();
    }

    @Test void onlyLeaderSeesStartAndItIsEnabledOnlyWhenEveryoneIsReady() {
        lobby("ts", "ts", ready("ts", Character.USAGI), new PlayerEntry("jy", null, false));
        assertTrue(session.showsStart());
        assertFalse(session.canStart());

        lobby("ts", "ts", ready("ts", Character.USAGI), ready("jy", Character.CHIIKAWA));
        assertTrue(session.canStart());

        GameSession other = new GameSession(new GameSessionTest.FakeOutbox());
        other.accept(Message.welcome("jy"));
        other.accept(Message.roomState("WAITING", List.of(ready("ts", Character.USAGI), ready("jy", Character.CHIIKAWA)), "ts"));
        assertFalse(other.showsStart());
        assertFalse(other.canStart());
        assertFalse(StartConfirm.decide(other, true));
    }

    @Test void oneTwoAndThreeReadyPlayersCanBeStartedByLeader() {
        Character[] characters = Character.values();
        for (int count = 1; count <= 3; count++) {
            var box = new GameSessionTest.FakeOutbox();
            var leader = new GameSession(box);
            leader.accept(Message.welcome("p0"));
            PlayerEntry[] players = new PlayerEntry[count];
            for (int i = 0; i < count; i++) players[i] = ready("p" + i, characters[i]);
            leader.accept(Message.roomState("WAITING", List.of(players), "p0"));
            assertTrue(leader.canStart(), count + "명");
            assertTrue(StartConfirm.decide(leader, true));
            assertEquals(Message.start(), box.sent.getLast());
        }
    }

    @Test void onlyYesSendsStartAndNoOrClosedDialogSendsNothing() {
        lobby("ts", "ts", ready("ts", Character.USAGI));
        // 아니요·Esc·Enter(기본 단추가 아니요)·창 닫기는 모두 예가 아닌 결과다.
        assertFalse(StartConfirm.decide(session, false));
        assertEquals(0, starts());

        assertTrue(StartConfirm.decide(session, true));
        assertEquals(1, starts());
        assertEquals(StartConfirm.QUESTION, "게임을 시작하시겠습니까?");
        assertEquals("예", StartConfirm.YES);
        assertEquals("아니요", StartConfirm.NO);
    }

    @Test void pendingStartIsNotSentTwiceUntilServerAnswers() {
        lobby("ts", "ts", ready("ts", Character.USAGI));
        assertTrue(session.startGame());
        assertFalse(session.canStart());
        assertFalse(session.startGame());
        assertEquals(1, starts());

        session.accept(Message.reject(MessageType.START, RejectCode.NOT_ALL_READY));
        assertTrue(session.notice().isPresent());
        assertTrue(session.canStart());
        assertTrue(session.startGame());
        assertEquals(2, starts());

        session.accept(Message.roomState("IN_GAME", List.of(ready("ts", Character.USAGI)), "ts"));
        assertFalse(session.canStart());
        assertFalse(session.startGame());
        assertEquals(2, starts());
    }

    @Test void eligibilityLostWhileConfirmingBlocksYes() {
        lobby("ts", "ts", ready("ts", Character.USAGI), ready("jy", Character.CHIIKAWA));
        assertTrue(session.canStart());
        // 확인 창이 열린 사이 jy가 준비를 풀었다.
        lobby("ts", "ts", ready("ts", Character.USAGI), new PlayerEntry("jy", Character.CHIIKAWA, false));
        assertFalse(StartConfirm.decide(session, true));
        // 새 사람이 들어왔다.
        lobby("ts", "ts", ready("ts", Character.USAGI), ready("jy", Character.CHIIKAWA), new PlayerEntry("guest", null, false));
        assertFalse(StartConfirm.decide(session, true));
        assertEquals(0, starts());
    }

    @Test void leadershipMovesToNextEarliestPlayerWhenLeaderLeaves() {
        session.accept(Message.welcome("jy"));
        lobby("jy", "ts", ready("ts", Character.USAGI), ready("jy", Character.CHIIKAWA), ready("guest", Character.HACHIWARE));
        assertFalse(session.showsStart());
        lobby("jy", "jy", ready("jy", Character.CHIIKAWA), ready("guest", Character.HACHIWARE));
        assertTrue(session.showsStart());
        assertTrue(session.canStart());
        // 방장을 잃으면 확인 창에서 예를 골라도 보내지 않는다.
        lobby("jy", "guest", ready("guest", Character.HACHIWARE));
        assertFalse(StartConfirm.decide(session, true));
    }

    @Test void roomStateWithLeaderOutsideRosterDisconnects() {
        lobby("ts", "ts", ready("ts", Character.USAGI));
        session.accept(new Message(MessageType.ROOM_STATE,
                Map.of(Message.PHASE, "WAITING", Message.PLAYERS, "ts:USAGI:READY", Message.LEADER, "ghost")));
        assertEquals(ScreenState.CONNECT, session.screen());
        assertEquals(1, outbox.closed);
    }

    @Test void readyNeverSendsStart() {
        lobby("ts", "ts", new PlayerEntry("ts", Character.USAGI, false));
        session.ready();
        assertEquals(List.of(Message.ready()), outbox.sent);
    }
}
