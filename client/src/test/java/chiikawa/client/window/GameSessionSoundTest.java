package chiikawa.client.window;

import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.model.CardKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RejectCode;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.client.window.WindowBattleFixtures.*;

/** 효과음은 서버가 확정한 사건과 실제로 보낸 요청에서만 나고, 한 번만 꺼내진다. */
class GameSessionSoundTest {
    private final List<Message> sent = new ArrayList<>();
    private final GameSession session = new GameSession(new Outbox() {
        public void connect(String host, int port, Message first) { sent.add(first); }
        public void send(Message message) { sent.add(message); }
        public void close() {}
    });

    private void state(int monsterHp, int myHp, int shield, String turn) {
        var monster = new BattleEntries.MonsterEntry("큰괴물", monsterHp, 80, 0, 0, MONSTER.intent());
        session.accept(Message.battleState(1, turn, 60000, "ONGOING", monster,
                List.of(player("jy", myHp, shield, 3, "ALIVE"), player("ts", 40, 0, 3, "ALIVE"))));
    }

    private void phase(RunPhase phase) {
        session.accept(Message.runState(phase, 1, "1-1", List.of("1-1"),
                phase == RunPhase.VOTE ? List.of("2-1") : List.of(), List.of(), List.of(), 20000, 3));
    }

    @Test void joiningAndStartingABattleEachSoundOnce() {
        session.connect("localhost", "5000", "jy");
        assertEquals(List.of(SoundCue.TAP), session.takeSounds());
        session.accept(Message.welcome("jy"));
        assertEquals(List.of(SoundCue.JOIN), session.takeSounds());
        state(80, 40, 0, "ts");
        assertEquals(List.of(SoundCue.BATTLE_START), session.takeSounds());
        state(80, 40, 0, "ts");
        assertTrue(session.takeSounds().isEmpty(), "same state is silent");
    }

    @Test void combatSoundsFollowServerStateNotClicks() {
        session.accept(Message.welcome("jy"));
        state(80, 40, 0, "jy");
        session.takeSounds();
        session.accept(Message.hand(List.of(new HandCard("c1", CardKind.KONG, false))));
        session.playCard("c1");
        assertTrue(session.takeSounds().isEmpty(), "card sound waits for the server");
        session.accept(Message.battleLog("jy", "KONG", List.of(new EffectEntry(BattleEntries.MONSTER_TARGET, "DAMAGE", 6))));
        assertEquals(List.of(SoundCue.CARD), session.takeSounds());
        state(74, 32, 0, "ts");
        assertEquals(List.of(SoundCue.HIT, SoundCue.HURT), session.takeSounds());
        state(74, 36, 5, "jy");
        assertEquals(List.of(SoundCue.HEAL, SoundCue.SHIELD, SoundCue.TURN), session.takeSounds());
        session.accept(Message.battleLog(BattleEntries.MONSTER_TARGET, "PUNCH", List.of()));
        session.accept(Message.battleLog("jy", "TIMEOUT", List.of()));
        assertTrue(session.takeSounds().isEmpty(), "non-card logs are silent");
    }

    @Test void battleAndRunOutcomesDoNotDoubleUp() {
        session.accept(Message.welcome("jy"));
        session.takeSounds();
        state(80, 40, 0, "jy");
        session.accept(Message.battleEnd("VICTORY"));
        assertEquals(List.of(SoundCue.BATTLE_START, SoundCue.BATTLE_WIN), session.takeSounds());

        session.accept(Message.battleState(1, "jy", 60000, "ONGOING", MONSTER,
                List.of(player("jy", 40, 0, 3, "ALIVE")), MonsterKind.ANOKO));
        session.takeSounds();
        session.accept(Message.battleEnd("VICTORY"));
        assertTrue(session.takeSounds().isEmpty(), "final boss win is covered by the run fanfare");
        phase(RunPhase.VICTORY);
        assertEquals(List.of(SoundCue.RUN_VICTORY), session.takeSounds());
        phase(RunPhase.VICTORY);
        assertTrue(session.takeSounds().isEmpty());
    }

    @Test void defeatSoundsOnceForTheRun() {
        session.accept(Message.welcome("jy"));
        state(80, 40, 0, "jy");
        session.takeSounds();
        session.accept(Message.battleEnd("DEFEAT"));
        assertTrue(session.takeSounds().isEmpty());
        phase(RunPhase.DEFEAT);
        assertEquals(List.of(SoundCue.RUN_DEFEAT), session.takeSounds());
    }

    @Test void refusalsAndLostConnectionUseTheErrorSound() {
        session.endTurn();
        assertEquals(List.of(SoundCue.ERROR), session.takeSounds());
        session.accept(Message.welcome("jy"));
        session.takeSounds();
        session.accept(Message.reject(MessageType.READY, RejectCode.values()[0]));
        assertEquals(List.of(SoundCue.ERROR), session.takeSounds());
        session.disconnected();
        assertEquals(List.of(SoundCue.ERROR), session.takeSounds());
    }

    @Test void leavingIsSilentAndClearsPendingSounds() {
        session.accept(Message.welcome("jy"));
        session.ready();
        session.leave();
        assertTrue(session.takeSounds().isEmpty());
    }

    @Test void chatIsSilent() {
        session.accept(Message.welcome("jy"));
        session.takeSounds();
        session.sendChat("안녕");
        session.accept(Message.chatMessage("ts", "안녕"));
        assertTrue(session.takeSounds().isEmpty());
    }
}
