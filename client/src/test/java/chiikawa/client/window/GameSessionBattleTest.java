package chiikawa.client.window;

import chiikawa.client.BattleLogText;
import chiikawa.common.model.CardKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.client.window.WindowBattleFixtures.*;

class GameSessionBattleTest {
    private final List<Message> sent = new ArrayList<>();
    private final GameSession session = new GameSession(new Outbox() {
        public void connect(String host, int port, Message first) { sent.add(first); }
        public void send(Message message) { sent.add(message); }
        public void close() {}
    });

    private void state(String turn, String status, String result, int hp) {
        session.accept(Message.battleState(1, turn, 60000, result, MONSTER,
                List.of(player("jy", hp, 0, 0, status), player("ts", 40, 0, 3, "ALIVE"))));
    }

    private void enter() {
        session.accept(Message.welcome("jy"));
        state("jy", "ALIVE", "ONGOING", 40);
    }

    @Test void endTurnIsGuardedAndDoesNotPredictState() {
        assertFalse(session.canAct());
        session.endTurn();
        assertTrue(sent.isEmpty());
        assertTrue(session.notice().isPresent());
        enter();
        assertTrue(session.canAct());
        session.endTurn();
        assertEquals(List.of(Message.endTurn()), sent);
        assertEquals("jy", session.battle().turn());
        for (String status : List.of("DOWN", "LEFT")) {
            state("jy", status, "ONGOING", 0);
            assertFalse(session.canAct());
            session.endTurn();
        }
        state("ts", "ALIVE", "ONGOING", 40);
        session.endTurn();
        state("jy", "ALIVE", "VICTORY", 40);
        session.endTurn();
        assertEquals(1, sent.size());
    }

    @Test void differencesBelongToEachStateAndAreConsumedOnlyOnce() {
        enter();
        assertTrue(session.takeChanges().isEmpty());
        state("jy", "ALIVE", "ONGOING", 32);
        assertEquals(List.of(new StateChange(StateChange.Kind.HP_DOWN, "jy", 8)), session.takeChanges());
        assertTrue(session.takeChanges().isEmpty());
        state("jy", "ALIVE", "ONGOING", 32);
        assertTrue(session.takeChanges().isEmpty());
        state("jy", "ALIVE", "ONGOING", 28);
        session.disconnected();
        assertTrue(session.takeChanges().isEmpty());
    }

    @Test void logsUseSharedFormatterAndKeepLastTen() {
        enter();
        var expected = new ArrayList<String>();
        for (int i = 0; i < 12; i++) {
            var log = Message.battleLog("p" + i, "TIMEOUT", List.of());
            session.accept(log);
            expected.add(BattleLogText.format(log, MONSTER.name()));
        }
        assertEquals(expected.subList(2, 12), session.battleLogLines());
    }

    @Test void directCardsSendTwiceEvenWhenDimmedWithoutPredictingHandOrEnergy() {
        enter();
        session.accept(Message.hand(List.of(new HandCard("c1", CardKind.COMBO))));
        session.playCard("c1");
        session.playCard("c1");
        assertEquals(List.of(Message.play("c1"), Message.play("c1")), sent);
        assertTrue(sent.getFirst().field(Message.TARGET).isEmpty());
        assertEquals(1, session.battle().hand().size());
        assertEquals(0, session.battle().players().getFirst().energy());
    }

    @Test void allyCardSelectsTargetAndCancelDoesNotSend() {
        enter();
        session.accept(Message.hand(List.of(new HandCard("c1", CardKind.GUARD))));
        session.playCard("c1");
        assertTrue(sent.isEmpty());
        assertEquals(List.of("jy", "ts"), session.targetSelection().orElseThrow().candidates());
        session.chooseTarget("missing");
        assertTrue(sent.isEmpty());
        session.chooseTarget("ts");
        assertEquals(List.of(Message.play("c1", "ts")), sent);
        assertTrue(session.targetSelection().isEmpty());
        session.playCard("c1");
        session.cancelTarget();
        assertTrue(session.targetSelection().isEmpty());
        assertEquals(1, sent.size());
    }

    @Test void invalidActionsDoNotSendAndSelectionFollowsAuthoritativeState() {
        enter();
        session.accept(Message.hand(List.of(new HandCard("c1", CardKind.GUARD))));
        session.playCard("missing");
        assertTrue(sent.isEmpty());
        session.playCard("c1");
        state("ts", "ALIVE", "ONGOING", 40);
        assertTrue(session.targetSelection().isEmpty());
        session.playCard("c1");
        session.chooseTarget("jy");
        assertTrue(sent.isEmpty());
        state("jy", "ALIVE", "ONGOING", 40);
        session.playCard("c1");
        session.accept(Message.hand(List.of()));
        assertTrue(session.targetSelection().isEmpty());
        session.accept(Message.hand(List.of(new HandCard("c1", CardKind.GUARD))));
        session.playCard("c1");
        session.leave();
        assertTrue(session.targetSelection().isEmpty());
        assertFalse(session.canAct());
    }

    @Test void rejectPreservesServerValuesAndNewActionClearsNotice() {
        enter();
        session.accept(Message.hand(List.of(new HandCard("c1", CardKind.COMBO))));
        session.playCard("c1");
        session.accept(Message.reject(chiikawa.common.protocol.MessageType.PLAY,
                chiikawa.common.protocol.RejectCode.NOT_YOUR_TURN, "차례가 아닙니다"));
        assertEquals("차례가 아닙니다", session.notice().orElseThrow().text());
        assertEquals(40, session.battle().players().getFirst().hp());
        assertEquals(1, session.battle().hand().size());
        session.playCard("c1");
        assertTrue(session.notice().isEmpty());
        assertEquals(2, sent.size());
    }
}
