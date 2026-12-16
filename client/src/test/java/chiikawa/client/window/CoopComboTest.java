package chiikawa.client.window;

import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.Message;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoopComboTest {
    private final CoopCombo combo = new CoopCombo();

    private void boost(String from) {
        combo.log(Message.battleLog(from, "BOOST", List.of(new EffectEntry("토끼", "BUFF", 3))));
    }

    @Test void allyBoostTriggersOnceForAnyMultiHit() {
        for (String action : List.of("COMBO", "FLURRY+", "RAMPAGE++")) {
            boost("친구");
            combo.log(Message.battleLog("토끼", action, List.of()));
            combo.log(Message.battleLog("토끼", action, List.of()));
            var bursts = combo.take();
            assertEquals(1, bursts.size());
            assertEquals("친구", bursts.getFirst().giver());
            assertEquals(3, bursts.getFirst().bonus());
            assertTrue(combo.take().isEmpty());
        }
    }

    @Test void noSelfExpiredOrConsumedBuff() {
        boost("토끼");
        combo.log(Message.battleLog("토끼", "COMBO", List.of()));
        boost("친구");
        combo.sync(List.of());
        combo.log(Message.battleLog("토끼", "COMBO", List.of()));
        boost("친구");
        combo.log(Message.battleLog("토끼", "SCRATCH", List.of()));
        combo.log(Message.battleLog("토끼", "COMBO", List.of()));
        assertTrue(combo.take().isEmpty());
    }

    @Test void speedCycles() {
        assertEquals(600, BattleSpeed.NORMAL.next().scaled(900));
        assertEquals(450, BattleSpeed.FAST.next().scaled(900));
        assertEquals(BattleSpeed.NORMAL, BattleSpeed.FASTER.next());
    }
}
