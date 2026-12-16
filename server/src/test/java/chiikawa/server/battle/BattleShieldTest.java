package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.Message;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** 회귀: 아군 보호막은 몬스터 행동을 받을 때까지 남고, 다음 라운드로 넘어갈 때만 사라진다. */
class BattleShieldTest {

    private static List<Card> deck(String prefix, CardKind kind) {
        List<Card> cards = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            cards.add(new Card(prefix + i, kind));
        }
        return cards;
    }

    /** 가: 지키기만 든 치이카와, 나: 할퀴기만 든 우사기(쓰지 않는다). */
    private static Battle guardThenAlly(int openingShield) {
        List<Seat> seats = List.of(
                new Seat("가", Character.CHIIKAWA, 40, 40, deck("a", CardKind.GUARD), true),
                new Seat("나", Character.USAGI, 30, 30, deck("b", CardKind.SCRATCH), true));
        Battle battle = new Battle(seats, MonsterKind.DEKATSUYO, new Random(1),
                new RunStatistics(List.of("가", "나")), openingShield);
        battle.start();
        return battle;
    }

    private static Card guardInHand(Battle battle) {
        return battle.player("가").pile().hand().stream()
                .filter(card -> card.kind() == CardKind.GUARD).findFirst().orElseThrow();
    }

    private static BattleResult.Accepted accepted(BattleResult result) {
        return assertInstanceOf(BattleResult.Accepted.class, result);
    }

    @Test
    void 앞_차례_동료가_준_보호막은_내_차례가_시작돼도_남는다() {
        Battle battle = guardThenAlly(0);
        accepted(battle.play("가", guardInHand(battle).id(), "나"));
        int given = battle.player("나").shield();
        assertTrue(given > 0);

        battle.endTurn("가");

        assertEquals(Optional.of("나"), battle.currentTurn());
        assertEquals(given, battle.player("나").shield(), "나의 차례 시작이 보호막을 지우면 안 된다");
    }

    @Test
    void 아군_보호막은_몬스터_공격을_막고_다음_라운드에서야_사라진다() {
        Battle battle = guardThenAlly(0);
        accepted(battle.play("가", guardInHand(battle).id(), "가"));
        accepted(battle.play("가", guardInHand(battle).id(), "나"));
        battle.endTurn("가");

        BattleResult.Accepted monsterTurn = accepted(battle.endTurn("나"));

        List<EffectEntry> effects = monsterTurn.logs().stream()
                .filter(log -> log.field(Message.ACTOR).orElseThrow().equals("@MONSTER"))
                .flatMap(log -> EffectEntry.decodeList(log.field(Message.EFFECTS).orElseThrow()).stream())
                .toList();
        assertTrue(effects.stream().anyMatch(effect -> effect.kind().equals("BLOCKED")),
                "몬스터 공격이 보호막에 막혀야 한다: " + effects);
        assertEquals(2, battle.round());
        assertEquals(Optional.of("가"), battle.currentTurn());
        assertEquals(0, battle.player("가").shield());
        assertEquals(0, battle.player("나").shield());
    }

    @Test
    void 시작_보호막은_첫_라운드에_유지되고_동료_보호막과_합쳐진다() {
        Battle battle = guardThenAlly(3);
        assertEquals(3, battle.player("가").shield());
        assertEquals(3, battle.player("나").shield());

        accepted(battle.play("가", guardInHand(battle).id(), "나"));
        int stacked = battle.player("나").shield();
        assertTrue(stacked > 3);
        battle.endTurn("가");

        assertEquals(stacked, battle.player("나").shield(), "첫 라운드에 시작 보호막으로 덮어쓰면 안 된다");
        assertEquals(3, battle.player("가").shield());
    }

    @Test
    void 시작_보호막은_다음_라운드에_다시_주지_않는다() {
        Battle battle = guardThenAlly(3);
        battle.endTurn("가");
        battle.endTurn("나");

        assertEquals(2, battle.round());
        assertEquals(0, battle.player("가").shield());
        assertEquals(0, battle.player("나").shield());
    }
}
