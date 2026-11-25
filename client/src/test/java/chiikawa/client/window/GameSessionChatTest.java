package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import chiikawa.common.model.RunPhase;
import chiikawa.common.model.CardKind;
import static chiikawa.client.window.WindowBattleFixtures.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class GameSessionChatTest {
    private final GameSessionTest.FakeOutbox outbox = new GameSessionTest.FakeOutbox();
    private final GameSession session = new GameSession(outbox);
    private void join() { GameSessionTest.enterLobby().forEach(session::accept); }

    @Test void sendOnlyAfterWelcomeAndWaitForEcho() {
        assertFalse(session.sendChat("안녕")); assertTrue(outbox.sent.isEmpty());
        join();
        assertTrue(session.sendChat("  안녕  "));
        assertEquals(List.of(Message.chat("안녕")), outbox.sent);
        assertTrue(session.chatEntries().isEmpty());
        session.accept(Message.chatMessage("태식", "안녕"));
        assertEquals("[태식] 안녕", session.chatEntries().getFirst().toString());
    }

    @Test void validationAndServerRejectionDoNotChangeGame() {
        join();
        assertFalse(session.sendChat(" ")); assertFalse(session.sendChat("a|b"));
        assertFalse(session.sendChat("가".repeat(201))); assertTrue(outbox.sent.isEmpty());
        session.accept(Message.reject(MessageType.CHAT, RejectCode.CHAT_TOO_FAST));
        assertEquals(ScreenState.LOBBY, session.screen());
        assertTrue(session.chatEntries().isEmpty());
        assertEquals(RejectCode.CHAT_TOO_FAST.defaultMessage(), session.notice().orElseThrow().text());
    }

    @Test void boundedImmutableHistoryAndLeaveDisconnectClear() {
        join();
        for (int i = 0; i < 101; i++) session.accept(Message.chatMessage("태식", "글" + i));
        assertEquals(100, session.chatEntries().size());
        assertEquals("글1", session.chatEntries().getFirst().text());
        assertThrows(UnsupportedOperationException.class, () -> session.chatEntries().clear());
        session.leave(); assertTrue(session.chatEntries().isEmpty());
        join(); session.accept(Message.chatMessage("태식", "새방"));
        session.disconnected(); assertTrue(session.chatEntries().isEmpty());
    }

    @Test void receivedCountKeepsGrowingPastTheLimitAndResetsOnLeave() {
        assertEquals(0, session.chatReceived());
        join();
        session.sendChat("안녕");
        assertEquals(0, session.chatReceived());
        for (int i = 0; i < 102; i++) session.accept(Message.chatMessage("태식", "글" + i));
        assertEquals(102, session.chatReceived());
        assertEquals(100, session.chatEntries().size());
        session.leave();
        assertEquals(0, session.chatReceived());
        join(); session.accept(Message.chatMessage("지용", "새방"));
        assertEquals(1, session.chatReceived());
        session.disconnected();
        assertEquals(0, session.chatReceived());
    }

    @Test void allSignalsUseNormalChat() {
        join();
        for (String text : ChatRules.QUICK_SIGNALS) assertTrue(session.sendChat(text));
        assertEquals(ChatRules.QUICK_SIGNALS.stream().map(Message::chat).toList(), outbox.sent);
    }

    @Test void chatDoesNotCancelCardTargetOrMutateBattle() {
        session.accept(Message.welcome("jy"));
        session.accept(Message.battleState(1, "jy", 60000, "ONGOING", MONSTER,
                List.of(player("jy", 40, 0, 3, "ALIVE"), player("ts", 40, 0, 3, "ALIVE"))));
        session.accept(Message.hand(List.of(new BattleEntries.HandCard("c1", CardKind.GUARD))));
        session.playCard("c1");
        var selection = session.targetSelection().orElseThrow();
        session.sendChat("내가 막을게"); session.accept(Message.chatMessage("ts", "좋아!"));
        assertEquals(selection, session.targetSelection().orElseThrow());
        assertEquals("jy", session.battle().turn());
        assertEquals(40, session.battle().players().getFirst().hp());
        session.chooseTarget("ts");
        assertEquals(List.of(Message.chat("내가 막을게"), Message.play("c1", "ts")), outbox.sent);
    }

    @Test void invalidServerChatClosesAndClearsHistory() {
        join(); session.accept(Message.chatMessage("태식", "안녕"));
        session.accept(new Message(MessageType.CHAT_MESSAGE));
        assertEquals(ScreenState.CONNECT, session.screen());
        assertTrue(session.chatEntries().isEmpty()); assertEquals(1, outbox.closed);
    }

    @Test void rematchKeepsChatInSameRoom() {
        join(); session.accept(Message.chatMessage("태식", "다시하자"));
        session.accept(Message.runState(RunPhase.DEFEAT, 1, "1-1", List.of(), List.of(), List.of(), List.of(), 0, 1));
        session.rematch();
        session.accept(Message.roomState("WAITING", List.of(new PlayerEntry("태식", null, false))));
        assertEquals(ScreenState.LOBBY, session.screen());
        assertEquals("다시하자", session.chatEntries().getFirst().text());
        assertTrue(session.sendChat("준비할게"));
    }

    @Test void historyAndChatAvailableAcrossAllGameScreens() {
        join(); session.accept(Message.chatMessage("태식", "유지"));
        for (RunPhase phase : List.of(RunPhase.VOTE, RunPhase.BATTLE, RunPhase.REWARD, RunPhase.UPGRADE,
                RunPhase.VICTORY, RunPhase.DEFEAT)) {
            if (phase == RunPhase.BATTLE) session.accept(GameSessionTest.battleState("다른사람"));
            session.accept(Message.runState(phase, 1, "1-1", List.of(), List.of(), List.of(), List.of(), 0, 1));
            assertTrue(session.sendChat(phase.name()));
            assertEquals(1, session.chatEntries().size());
        }
    }
}
