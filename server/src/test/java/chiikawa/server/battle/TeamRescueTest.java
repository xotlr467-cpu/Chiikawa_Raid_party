package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RejectCode;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class TeamRescueTest {
    @Test void badRequestsDoNotSpendRescueAndRevivalRoundsUp() {
        var deck = IntStream.rangeClosed(1, 10).mapToObj(i -> new Card("c" + i, CardKind.HIT)).toList();
        var seats = List.of(new Seat("가", Character.HACHIWARE, 35, 35, deck, true),
                new Seat("나", Character.HACHIWARE, 0, 35, deck, true),
                new Seat("다", Character.HACHIWARE, 0, 35, deck, false));
        var rescue = new TeamRescue();
        var battle = new Battle(seats, MonsterKind.ACORN, new Random(1),
                new RunStatistics(List.of("가", "나", "다")), 0, rescue);
        battle.start();
        var user = battle.player("가");
        user.setEnergy(1);
        assertEquals(new BattleResult.Rejected(RejectCode.NOT_ENOUGH_ENERGY), battle.play("가", Message.RESCUE, "나"));
        assertEquals(1, user.energy());
        user.setEnergy(3);
        assertEquals(new BattleResult.Rejected(RejectCode.TARGET_INVALID), battle.play("가", Message.RESCUE, "다"));
        assertTrue(rescue.available());
        assertInstanceOf(BattleResult.Accepted.class, battle.play("가", Message.RESCUE, "나"));
        assertEquals(11, battle.player("나").hp());
        assertEquals(1, user.energy());
        assertFalse(rescue.available());
        battle.endTurn("가");
        assertEquals("나", battle.currentTurn().orElseThrow());
        assertEquals(5, battle.player("나").handCards().size());
    }
}
