package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class AnokoPhaseTest {
    private static Battle fight() {
        var cards = IntStream.rangeClosed(1, 5).mapToObj(i -> new Card("c" + i, CardKind.KONG)).toList();
        var battle = new Battle(List.of(new Seat("ts", Character.CHIIKAWA, 40, 40, cards, true)),
                MonsterKind.ANOKO, new Random(1));
        assertInstanceOf(BattleResult.Accepted.class, battle.start());
        return battle;
    }

    @Test
    void crossingHalfStartsPhaseTwoWithWarningBeforeItsAttack() {
        var battle = fight();
        assertEquals("1", battle.snapshot(0).field(Message.BOSS_PHASE).orElseThrow());
        int half = MonsterKind.ANOKO.maxHp(1) / 2;
        battle.monster().setHp(half + 5);
        long turn = battle.turnSeq();
        assertInstanceOf(BattleResult.Accepted.class, battle.play("ts", "c1", null));
        var codec = new MessageCodec();
        var state = codec.decode(codec.encode(battle.snapshot(0)));
        assertEquals("2", state.field(Message.BOSS_PHASE).orElseThrow());
        assertEquals(half, battle.monster().hp());
        assertEquals(turn, battle.turnSeq());
        assertEquals(40, battle.player("ts").hp());
        assertEquals(MonsterAction.ROAR, MonsterEntry.decode(state.field(Message.MONSTER).orElseThrow()).intent());

        assertInstanceOf(BattleResult.Accepted.class, battle.endTurn("ts"));
        assertEquals(40, battle.player("ts").hp());
        assertEquals(MonsterAction.QUAKE, battle.monster().intent());
        assertInstanceOf(BattleResult.Accepted.class, battle.endTurn("ts"));
        assertEquals(28, battle.player("ts").hp());
        assertEquals(MonsterAction.SMASH, battle.monster().intent());
    }

    @Test
    void aKillingBlowDoesNotInterruptVictoryWithAPhaseChange() {
        var battle = fight();
        battle.monster().setHp(4);
        assertInstanceOf(BattleResult.Accepted.class, battle.play("ts", "c1", null));
        assertEquals(BattleOutcome.VICTORY, battle.outcome());
        assertEquals("1", battle.snapshot(0).field(Message.BOSS_PHASE).orElseThrow());
    }
}
