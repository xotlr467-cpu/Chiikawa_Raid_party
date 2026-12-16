package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import chiikawa.server.battle.BattleTestAccess;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunReviveTest {
    @Test void rescueUsesEnergyOnceAcrossBattlesWithoutChangingTurns() {
        var run = run("가", "나", "다");
        run.start();
        for (String name : List.of("가", "나", "다")) run.vote(name, "1-2");
        var battle = run.battle();
        BattleTestAccess.setPlayerHp(battle, "가", 0);
        accepted(run.play("가", BattleTestAccess.attackCard(run.battle(), "가"), null));
        var codec = new MessageCodec();
        var state = codec.decode(codec.encode(battle.snapshot(5000)));
        assertEquals("true", field(state, Message.RESCUE_AVAILABLE));
        assertEquals(RejectCode.TARGET_INVALID, rejected(run.play("나", Message.RESCUE, "다")));
        assertEquals(RejectCode.TARGET_INVALID, rejected(run.play("나", Message.RESCUE, null)));
        long seq = run.timerSeq();
        var messages = accepted(run.play("나", Message.RESCUE, "가"));
        assertEquals(Message.RESCUE, field(last(messages, MessageType.BATTLE_LOG), Message.ACTION));
        var after = last(messages, MessageType.BATTLE_STATE);
        var players = BattleEntries.BattlePlayerEntry.decodeList(field(after, Message.PLAYERS));
        assertEquals("ALIVE", players.getFirst().state());
        assertEquals(9, players.getFirst().hp());
        assertEquals(1, players.get(1).energy());
        assertEquals("나", field(after, Message.TURN));
        assertEquals(seq, run.timerSeq());
        assertTrue(after.field(Message.RESCUE_AVAILABLE).isEmpty());
        win(run);
        for (String name : List.of("가", "나", "다")) run.vote(name, "2-2");
        assertNotSame(battle, run.battle());
        BattleTestAccess.setPlayerHp(run.battle(), "가", 0);
        accepted(run.play("가", BattleTestAccess.attackCard(run.battle(), "가"), null));
        assertEquals(RejectCode.TARGET_INVALID, rejected(run.play("나", Message.RESCUE, "가")));
        win(run);
        assertEquals(6, run.player("가").hp());
    }
}
