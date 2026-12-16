package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.Character;
import chiikawa.common.model.RunPhase;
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
        final List<String> connected = new ArrayList<>();
        int closed;

        @Override
        public void connect(String host, int port, Message first) {
            connected.add(host + ":" + port);
            sent.add(first);
        }

        @Override
        public void send(Message message) { sent.add(message); }

        @Override
        public void close() { closed++; }
    }

    private final FakeOutbox outbox = new FakeOutbox();
    private final GameSession session = new GameSession(outbox);

    static Message battleState(String turn) {
        return Message.battleState(1, turn, 60_000, "ONGOING",
                new MonsterEntry("큰괴물", 45, 45, 0, 0, MonsterAction.PUNCH),
                List.of(new BattlePlayerEntry("태식", Character.USAGI, 30, 30, 0, 0, 3, 5, 5, 0, "ALIVE")));
    }

    static List<Message> enterLobby() {
        return List.of(Message.welcome("태식"),
                Message.roomState("WAITING", List.of(new PlayerEntry("태식", null, false))));
    }

    @Test
    void rejectedNicknameCanReconnectToDifferentEndpoint() {
        session.connect("localhost", "1234", "ts");
        session.accept(Message.reject("HELLO", RejectCode.NICKNAME_INVALID));
        session.connect("other", "4321", "ts");
        assertEquals(List.of("localhost:1234", "other:4321"), outbox.connected);
        assertEquals(1, outbox.closed);
    }

    @Test
    void invalidNicknameLeavesConnectEnabled() {
        session.connect("localhost", "1234", "a|b");
        assertFalse(session.connecting());
        assertTrue(session.notice().isPresent());
        assertTrue(outbox.connected.isEmpty());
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

    private static Message runState(RunPhase phase) {
        return Message.runState(phase, 1, "1-1", List.of("1-1"), phase == RunPhase.VOTE ? List.of("2-1") : List.of(),
                List.of(), List.of(), phase == RunPhase.VOTE ? 20000 : 0, 3);
    }

    @Test
    void firstBattleStateOpensBattleAndRunEndOpensResult() {
        enterLobby().forEach(session::accept);
        session.accept(battleState("태식"));

        assertEquals(ScreenState.BATTLE, session.screen());
        assertEquals("태식", session.battle().turn());
        assertTrue(session.battle().isMyTurn());

        // 004: 전투 하나가 끝나도 판이 이어지면 결과 화면으로 가지 않는다.
        session.accept(Message.battleEnd("DEFEAT"));
        assertEquals(ScreenState.BATTLE, session.screen());

        session.accept(runState(RunPhase.DEFEAT));
        assertEquals(ScreenState.RESULT, session.screen());
        assertEquals("DEFEAT", session.battle().result());
        assertEquals(3, session.run().totalRounds());
    }

    @Test
    void voteOpensMapScreen() {
        enterLobby().forEach(session::accept);
        session.accept(runState(RunPhase.VOTE));

        assertEquals(ScreenState.MAP, session.screen());
        assertTrue(session.notice().isEmpty());
        assertEquals(List.of("2-1"), session.run().options());
    }

    @Test
    void rewardOpensChoiceScreen() {
        enterLobby().forEach(session::accept);
        session.accept(battleState("태식"));
        session.accept(runState(RunPhase.REWARD));

        assertEquals(ScreenState.CHOICE, session.screen());
        assertTrue(session.notice().isEmpty());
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

    // US1 접속·로비 (T013)

    @Test
    void connectOpensConnectionAndSendsHello() {
        session.connect(" localhost ", "5000", " 태식 ");

        assertEquals(List.of("localhost:5000"), outbox.connected);
        assertEquals(List.of(Message.helloWithResume("태식")), outbox.sent);
        assertTrue(session.connecting());
    }

    @Test
    void connectIgnoresSecondPressUntilAnswer() {
        session.connect("localhost", "5000", "태식");
        session.connect("localhost", "5000", "태식");

        assertEquals(1, outbox.connected.size());

        session.accept(Message.welcome("태식"));
        assertFalse(session.connecting());
    }

    @Test
    void connectWithBadPortShowsInfoAndSendsNothing() {
        session.connect("localhost", "abc", "태식");
        session.connect("localhost", "70000", "태식");

        assertTrue(outbox.connected.isEmpty());
        assertEquals(Notice.Kind.INFO, session.notice().orElseThrow().kind());
        assertFalse(session.connecting());
    }

    @Test
    void connectFailureAllowsRetry() {
        session.connect("localhost", "5000", "태식");
        session.connectFailed("localhost", 5000);

        assertFalse(session.connecting());
        session.connect("localhost", "5000", "태식");
        assertEquals(2, outbox.connected.size());
    }

    @Test
    void nicknameRejectKeepsConnectionForRetry() {
        for (RejectCode code : List.of(RejectCode.NICKNAME_INVALID, RejectCode.NICKNAME_INVALID)) {
            session.connect("localhost", "5000", "태식");
            session.accept(Message.reject(MessageType.HELLO, code, code.defaultMessage()));

            assertEquals(ScreenState.CONNECT, session.screen());
            assertEquals(code.defaultMessage(), session.notice().orElseThrow().text());
            assertFalse(session.connecting());
        }
        assertEquals(0, outbox.closed);
    }

    @Test
    void nicknameRetryOnOpenConnectionSendsOnlyHello() {
        session.connect("localhost", "5000", "태식");
        session.accept(Message.reject(MessageType.HELLO, RejectCode.NICKNAME_INVALID, "이미 사용 중인 닉네임입니다"));
        session.connect("localhost", "5000", "태식2");

        // 연결은 살아 있으므로 다시 연결하지 않고 HELLO만 보낸다.
        assertEquals(1, outbox.connected.size());
        assertEquals(Message.helloWithResume("태식2"), outbox.sent.get(outbox.sent.size() - 1));
    }

    @Test
    void roomRejectClosesConnectionAndStaysOnConnect() {
        for (RejectCode code : List.of(RejectCode.ROOM_FULL, RejectCode.GAME_IN_PROGRESS, RejectCode.VERSION_MISMATCH)) {
            FakeOutbox fresh = new FakeOutbox();
            GameSession other = new GameSession(fresh);
            other.connect("localhost", "5000", "태식");
            other.accept(Message.reject(MessageType.HELLO, code, code.defaultMessage()));

            assertEquals(1, fresh.closed, code.name());
            assertEquals(ScreenState.CONNECT, other.screen());
            assertEquals(code.defaultMessage(), other.notice().orElseThrow().text());
            assertFalse(other.connecting());

            // 닫은 뒤에는 다시 연결한다.
            other.connect("localhost", "5000", "태식");
            assertEquals(2, fresh.connected.size(), code.name());
        }
    }

    @Test
    void lobbyActionsSendRequests() {
        enterLobby().forEach(session::accept);
        session.select(Character.HACHIWARE);
        session.ready();
        session.unready();

        assertEquals(List.of(Message.select(Character.HACHIWARE), Message.ready(), Message.unready()),
                outbox.sent.subList(outbox.sent.size() - 3, outbox.sent.size()));
    }

    @Test
    void leaveSendsLeaveClosesAndReturnsToConnect() {
        enterLobby().forEach(session::accept);
        session.leave();

        assertEquals(Message.leave(), outbox.sent.get(outbox.sent.size() - 1));
        assertEquals(1, outbox.closed);
        assertEquals(ScreenState.CONNECT, session.screen());
        assertTrue(session.notice().isEmpty());
        assertEquals(null, session.room().nickname());
    }

    @Test
    void selectingWhileReadyStillSendsAndShowsHint() {
        session.accept(Message.welcome("태식"));
        session.accept(Message.roomState("WAITING", List.of(new PlayerEntry("태식", Character.USAGI, true))));
        session.select(Character.CHIIKAWA);

        assertEquals(Message.select(Character.CHIIKAWA), outbox.sent.get(outbox.sent.size() - 1));
        Notice notice = session.notice().orElseThrow();
        assertEquals(Notice.Kind.INFO, notice.kind());
        assertEquals("먼저 준비를 취소하세요", notice.text());
    }

    @Test
    void myEntryFollowsRoomState() {
        enterLobby().forEach(session::accept);
        assertEquals(new PlayerEntry("태식", null, false), session.me().orElseThrow());

        session.accept(Message.roomState("WAITING", List.of(new PlayerEntry("지용", Character.USAGI, false),
                new PlayerEntry("태식", Character.CHIIKAWA, true))));
        assertEquals(new PlayerEntry("태식", Character.CHIIKAWA, true), session.me().orElseThrow());
    }

    @Test
    void nextActionClearsOldRejectNotice() {
        enterLobby().forEach(session::accept);
        session.accept(Message.reject(MessageType.SELECT, RejectCode.CHARACTER_TAKEN, "이미 선택된 캐릭터입니다"));
        session.ready();

        assertTrue(session.notice().isEmpty());
    }

    // US4 결과·나가기 (T029)

    private void playUntilEnd(String result) {
        session.connect("localhost", "5000", "태식");
        enterLobby().forEach(session::accept);
        session.accept(battleState("태식"));
        session.accept(Message.battleLog("@MONSTER", "PUNCH",
                List.of(new chiikawa.common.protocol.BattleEntries.EffectEntry("태식", "DAMAGE", 8))));
        session.accept(Message.battleState(3, "태식", 0, "ONGOING",
                new MonsterEntry("큰괴물", 12, 45, 0, 0, MonsterAction.SWING),
                List.of(new BattlePlayerEntry("태식", Character.USAGI, 0, 30, 0, 0, 0, 0, 0, 0, "DOWN"))));
        session.accept(Message.battleEnd(result));
        session.accept(runState(result.equals("VICTORY") ? RunPhase.VICTORY : RunPhase.DEFEAT));
    }

    @Test
    void resultKeepsLastStateAndLogs() {
        playUntilEnd("DEFEAT");

        assertEquals(ScreenState.RESULT, session.screen());
        assertEquals("DEFEAT", session.battle().result());
        assertEquals(3, session.battle().round());
        assertEquals(12, session.battle().monster().hp());
        assertEquals("DOWN", session.battle().players().get(0).state());
        assertEquals(1, session.battle().logs().size());
        assertFalse(session.battle().isMyTurn());
    }

    @Test
    void leavingResultClearsBattleAndReconnectSendsNewHello() {
        playUntilEnd("VICTORY");
        session.leave();

        assertEquals(Message.leave(), outbox.sent.get(outbox.sent.size() - 1));
        assertEquals(1, outbox.closed);
        assertEquals(ScreenState.CONNECT, session.screen());
        assertTrue(session.battle().players().isEmpty());
        assertTrue(session.battle().logs().isEmpty());
        assertEquals("ONGOING", session.battle().result());
        assertTrue(session.room().players().isEmpty());

        session.connect("localhost", "5000", "태식");
        assertEquals(2, outbox.connected.size());
        assertEquals(Message.helloWithResume("태식"), outbox.sent.get(outbox.sent.size() - 1));

        // 새 방에서 다시 전투까지 간다 (SC-009).
        enterLobby().forEach(session::accept);
        session.accept(battleState("태식"));
        assertEquals(ScreenState.BATTLE, session.screen());
        assertTrue(session.battle().logs().isEmpty());
    }

    @Test
    void disconnectDuringBattleReturnsToConnectAndNoticeStays() {
        session.connect("localhost", "5000", "태식");
        enterLobby().forEach(session::accept);
        session.accept(battleState("태식"));
        session.disconnected();

        assertEquals(ScreenState.CONNECT, session.screen());
        Notice notice = session.notice().orElseThrow();
        assertEquals(Notice.Kind.DISCONNECTED, notice.kind());
        assertFalse(notice.expires());
        assertFalse(session.connecting());

        // 끊긴 뒤에는 새로 연결한다.
        session.connect("localhost", "5000", "태식");
        assertEquals(2, outbox.connected.size());
    }

    @Test
    void reconnectClearsDisconnectNotice() {
        session.connect("localhost", "5000", "태식");
        enterLobby().forEach(session::accept);
        session.disconnected();
        session.connect("localhost", "5000", "태식");
        session.accept(Message.welcome("태식"));

        assertTrue(session.notice().isEmpty());
    }
}
