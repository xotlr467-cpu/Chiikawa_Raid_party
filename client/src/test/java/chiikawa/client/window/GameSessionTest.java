package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GameSessionTest {

    /** 보낸 메시지와 닫힘을 기록만 하는 가짜 연결. */
    static final class FakeOutbox implements Outbox {
        final List<Message> sent = new ArrayList<>();
        int closed;

        @Override
        public void send(Message message) { sent.add(message); }

        @Override
        public void close() { closed++; }
    }

    private final FakeOutbox outbox = new FakeOutbox();
    private final GameSession session = new GameSession(outbox);

    static Message battleState(String turn) {
        return Message.battleState(1, turn, 60_000, "ONGOING",
                new MonsterEntry("큰괴물", 45, 45, 0, 0, MonsterAction.CLAW),
                List.of(new BattlePlayerEntry("태식", Character.USAGI, 30, 30, 0, 0, 3, 5, 5, 0, "ALIVE")));
    }

    static List<Message> enterLobby() {
        return List.of(Message.welcome("태식"),
                Message.roomState("WAITING", List.of(new PlayerEntry("태식", null, false))));
    }

    @Test
    void startsOnConnectScreenWithoutNotice() {
        assertEquals(ScreenState.CONNECT, session.screen());
        assertTrue(session.notice().isEmpty());
    }

    @Test
    void welcomeOpensLobby() {
        enterLobby().forEach(session::accept);

        assertEquals(ScreenState.LOBBY, session.screen());
        assertEquals("태식", session.room().nickname());
        assertEquals(1, session.room().players().size());
    }

    @Test
    void gameStartAloneKeepsLobby() {
        enterLobby().forEach(session::accept);
        session.accept(Message.gameStart(List.of(new PlayerEntry("태식", Character.USAGI, true))));

        assertEquals(ScreenState.LOBBY, session.screen());
    }

    @Test
    void firstBattleStateOpensBattleAndEndOpensResult() {
        enterLobby().forEach(session::accept);
        session.accept(battleState("태식"));

        assertEquals(ScreenState.BATTLE, session.screen());
        assertEquals("태식", session.battle().turn());
        assertTrue(session.battle().isMyTurn());

        session.accept(Message.battleEnd("DEFEAT"));

        assertEquals(ScreenState.RESULT, session.screen());
        assertEquals("DEFEAT", session.battle().result());
    }

    @Test
    void disconnectReturnsToConnectWithFreshViewsAndNotice() {
        enterLobby().forEach(session::accept);
        session.accept(battleState("태식"));
        var oldRoom = session.room();
        var oldBattle = session.battle();

        session.disconnected();

        assertEquals(ScreenState.CONNECT, session.screen());
        assertEquals(Notice.Kind.DISCONNECTED, session.notice().orElseThrow().kind());
        assertNotSame(oldRoom, session.room());
        assertNotSame(oldBattle, session.battle());
        assertEquals(null, session.room().nickname());
        assertTrue(session.battle().players().isEmpty());
    }

    @Test
    void rejectShowsServerMessageAndKeepsScreen() {
        enterLobby().forEach(session::accept);
        session.accept(Message.reject(MessageType.SELECT, RejectCode.CHARACTER_TAKEN, "이미 다른 사람이 골랐습니다"));

        assertEquals(ScreenState.LOBBY, session.screen());
        Notice notice = session.notice().orElseThrow();
        assertEquals(Notice.Kind.REJECT, notice.kind());
        assertEquals("이미 다른 사람이 골랐습니다", notice.text());
    }

    @Test
    void rejectWithoutMessageUsesDefaultTextOfCode() {
        session.accept(new Message(MessageType.REJECT, Map.of(Message.REQUEST, "PLAY", Message.CODE, "NOT_YOUR_TURN")));

        assertEquals(RejectCode.NOT_YOUR_TURN.defaultMessage(), session.notice().orElseThrow().text());
    }

    @Test
    void clearNoticeRemovesOnlyTheGivenNotice() {
        session.accept(Message.reject(MessageType.READY, RejectCode.NO_CHARACTER, "캐릭터를 먼저 선택하세요"));
        Notice first = session.notice().orElseThrow();
        session.accept(Message.reject(MessageType.READY, RejectCode.NOT_JOINED, "먼저 방에 들어와야 합니다"));

        // 4초가 지난 첫 알림을 지우려 해도 그 뒤에 온 알림은 남는다.
        session.clearNotice(first);
        assertEquals("먼저 방에 들어와야 합니다", session.notice().orElseThrow().text());

        session.clearNotice(session.notice().orElseThrow());
        assertTrue(session.notice().isEmpty());
    }

    @Test
    void listenerRunsOncePerHandledEvent() {
        int[] calls = {0};
        session.onChange(() -> calls[0]++);

        session.accept(Message.welcome("태식"));
        session.accept(battleState("태식"));
        session.disconnected();

        assertEquals(3, calls[0]);
    }

    @Test
    void connectFailureStaysOnConnectAndShowsAddress() {
        session.connectFailed("localhost", 5000);

        assertEquals(ScreenState.CONNECT, session.screen());
        assertEquals("서버에 연결할 수 없습니다 (localhost:5000)", session.notice().orElseThrow().text());
    }

    @Test
    void unreadableServerMessageClosesConnectionAndReturnsToConnect() {
        enterLobby().forEach(session::accept);
        session.accept(new Message(MessageType.ROOM_STATE, Map.of(Message.PHASE, "SOMETHING", Message.PLAYERS, "")));

        assertEquals(1, outbox.closed);
        assertEquals(ScreenState.CONNECT, session.screen());
        assertEquals(Notice.Kind.DISCONNECTED, session.notice().orElseThrow().kind());
    }

    @Test
    void disconnectAfterEntryRejectKeepsTheReason() {
        // 입장을 거절한 서버가 먼저 연결을 끊어도, 끊김 알림이 거절 이유를 덮지 않는다.
        session.accept(Message.reject(MessageType.HELLO, RejectCode.ROOM_FULL, "방이 가득 찼습니다"));
        session.disconnected();

        assertEquals(ScreenState.CONNECT, session.screen());
        assertEquals("방이 가득 찼습니다", session.notice().orElseThrow().text());
    }
}
