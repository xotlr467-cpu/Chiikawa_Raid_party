package chiikawa.client.window;

import chiikawa.common.model.*;
import chiikawa.common.protocol.*;
import chiikawa.common.protocol.RunEntries.*;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.client.window.WindowBattleFixtures.*;

class GameSessionRunTest {
    private final List<Message> sent = new ArrayList<>();
    private final GameSession session = new GameSession(new Outbox() {
        public void connect(String host,int port,Message first) { sent.add(first); }
        public void send(Message message) { sent.add(message); }
        public void close() {}
    });
    private void phase(RunPhase phase, List<String> waiting) {
        session.accept(Message.runState(phase,1,"1-1",List.of("1-1"),
                phase == RunPhase.VOTE ? List.of("2-1","2-2") : List.of(),List.of(),waiting,20000,3));
    }
    private void enter() { session.accept(Message.welcome("jy")); }
    private void battle() {
        session.accept(Message.battleState(1,"jy",60000,"ONGOING",MONSTER,List.of(player("jy",40,0,3,"ALIVE"))));
    }
    private void choices() {
        session.accept(Message.choices(ChoiceKind.REWARD,List.of(new ChoiceOption("r1",new CardRef(CardKind.KONG,true)))));
    }

    @Test void screensFollowRunPhasesAndBattleEndDoesNotEndRun() {
        enter(); phase(RunPhase.VOTE,List.of());
        assertEquals(ScreenState.MAP,session.screen()); assertTrue(session.notice().isEmpty());
        battle(); assertEquals(ScreenState.BATTLE,session.screen());
        phase(RunPhase.BATTLE,List.of()); assertTrue(session.canAct());
        session.accept(Message.battleEnd("VICTORY"));
        assertEquals(ScreenState.BATTLE,session.screen());
        phase(RunPhase.REWARD,List.of("jy","ts")); assertEquals(ScreenState.CHOICE,session.screen());
        phase(RunPhase.UPGRADE,List.of("jy")); assertEquals(ScreenState.CHOICE,session.screen());
        phase(RunPhase.VICTORY,List.of()); assertEquals(ScreenState.RESULT,session.screen());
        phase(RunPhase.DEFEAT,List.of()); assertEquals(ScreenState.RESULT,session.screen());
    }

    @Test void voteCanChangeButDoesNotPredictVotesOrMove() {
        enter(); phase(RunPhase.VOTE,List.of());
        session.vote("2-1"); session.vote("2-2"); session.vote("5-1");
        assertEquals(List.of(Message.vote("2-1"),Message.vote("2-2")),sent);
        assertTrue(session.run().votes().isEmpty()); assertEquals("1-1",session.run().node());
        phase(RunPhase.REWARD,List.of("jy")); session.vote("2-1");
        assertEquals(2,sent.size()); assertFalse(session.canAct());
    }

    @Test void choiceWaitsForAcknowledgementAndRejectAllowsRetry() {
        enter(); phase(RunPhase.REWARD,List.of("jy","ts")); choices();
        assertTrue(session.canChoose());
        session.choose("missing"); assertTrue(sent.isEmpty());
        session.choose("r1");
        assertEquals(List.of(Message.choose("r1")),sent);
        assertTrue(session.choicePending()); assertFalse(session.canChoose());
        assertEquals(List.of("jy","ts"),session.run().waiting());
        session.accept(Message.reject(MessageType.CHOOSE,RejectCode.OPTION_INVALID,"고를 수 없는 항목입니다"));
        assertTrue(session.canChoose()); assertFalse(session.choicePending());
        assertEquals("고를 수 없는 항목입니다",session.notice().orElseThrow().text());
        session.skip(); assertEquals(Message.choose(Message.SKIP),sent.getLast());
        phase(RunPhase.REWARD,List.of("ts"));
        assertTrue(session.waitingForOthers()); assertFalse(session.canChoose());
        session.choose("r1"); assertEquals(2,sent.size());
    }

    @Test void emptyUpgradeCanSkipAndLeavingClearsPendingAndRun() {
        enter(); phase(RunPhase.UPGRADE,List.of("jy"));
        session.accept(Message.choices(ChoiceKind.UPGRADE,List.of()));
        assertTrue(session.canChoose()); session.skip();
        assertEquals(List.of(Message.choose(Message.SKIP)),sent);
        session.leave(); assertFalse(session.choicePending());
        assertTrue(session.run().phase().isEmpty()); assertFalse(session.canChoose());
    }

    @Test void consecutiveUpgradesWithoutVoteAllowAnotherChoice() {
        enter();
        phase(RunPhase.UPGRADE, List.of("jy"));
        session.accept(Message.choices(ChoiceKind.UPGRADE, List.of()));
        session.skip();
        assertTrue(session.choicePending());
        session.accept(Message.runLog(LogEvent.MOVE, "2-1", "UPGRADE"));
        session.accept(Message.runState(RunPhase.UPGRADE, 2, "2-1", List.of("1-1", "2-1"),
                List.of(), List.of(), List.of("jy"), 20000, 3));
        assertFalse(session.canChoose());
        session.accept(Message.choices(ChoiceKind.UPGRADE, List.of()));
        assertTrue(session.canChoose());
    }

    @Test void directChangeFromRewardToUpgradeResetsPendingRequest() {
        enter(); phase(RunPhase.REWARD,List.of("jy")); choices(); session.choose("r1");
        assertTrue(session.choicePending());
        phase(RunPhase.UPGRADE,List.of("jy"));
        session.accept(Message.choices(ChoiceKind.UPGRADE,List.of()));
        assertFalse(session.choicePending()); assertTrue(session.canChoose());
    }

    @Test void nextBattleMoveClearsOldValuesBeforeHandAndDoesNotAnimateAcrossBattles() {
        enter(); battle();
        session.accept(Message.battleLog("jy","TIMEOUT",List.of()));
        session.accept(Message.battleEnd("VICTORY")); phase(RunPhase.VOTE,List.of());
        session.accept(Message.runLog(LogEvent.MOVE,"2-2","BATTLE"));
        assertTrue(session.battle().logs().isEmpty());
        assertNull(session.battle().monster());
        session.accept(Message.hand(List.of(new HandCard("c8",CardKind.COMBO))));
        battle(); phase(RunPhase.BATTLE,List.of());
        assertEquals("jy",session.battle().nickname());
        assertEquals("c8",session.battle().hand().getFirst().id());
        assertTrue(session.takeChanges().isEmpty()); assertTrue(session.canAct());
    }

    @Test void shopRefreshUnlocksFinalChoiceAndRestoresServiceState() {
        enter();
        phase(RunPhase.SHOP, List.of("jy"));
        var codec = new MessageCodec();
        Message sale = Message.shopChoices(List.of(new ChoiceOption("r1", CardRef.of(CardKind.KONG))),
                List.of(15), 50, TeamOffer.RELIC_BELL);
        session.accept(codec.decode(codec.encode(sale)));
        assertEquals(TeamOffer.RELIC_BELL, session.run().shopRelic().orElseThrow());
        session.choose(ShopActions.REFRESH);
        assertTrue(session.choicePending());
        Message update = sale.withField(Message.REFRESHED, "true").withField(Message.GOLD, "40");
        session.accept(codec.decode(codec.encode(update)));
        assertTrue(session.canChoose());
        assertTrue(session.run().shopRefreshed());
        session.choose(ShopActions.RELIC);
        assertEquals(List.of(Message.choose(ShopActions.REFRESH), Message.choose(ShopActions.RELIC)), sent);
        phase(RunPhase.VOTE, List.of());
        assertFalse(session.run().shopRefreshed());
        assertTrue(session.run().shopRelic().isEmpty());
    }
}
