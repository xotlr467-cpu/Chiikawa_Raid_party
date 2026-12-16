package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.client.BattleView;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import java.util.List;
import org.junit.jupiter.api.Test;

class BattleReadoutTest {
    private static final String M = BattleEntries.MONSTER_TARGET;

    private static BattlePlayerEntry player(String name, Character character, String state) {
        return new BattlePlayerEntry(name, character, 20, 30, 0, 0, 3, 5, 5, 0, state);
    }

    private static List<BattlePlayerEntry> three(String secondState) {
        return List.of(player("jy", Character.CHIIKAWA, "ALIVE"), player("ts", Character.HACHIWARE, secondState),
                player("p3", Character.USAGI, "ALIVE"));
    }

    private static BattleView view(String me, String turn, MonsterAction action, int buff, List<BattlePlayerEntry> players) {
        var view = new BattleView();
        view.accept(Message.welcome(me));
        view.accept(Message.battleState(2, turn, 60000, "ONGOING",
                new MonsterEntry("고블린", 30, 30, 0, buff, action), players));
        return view;
    }

    @Test
    void announcedSingleTargetGetsWarningAndDamage() {
        var view = new BattleView();
        view.accept(Message.welcome("jy"));
        view.accept(Message.battleState(1, "jy", 45000, "ONGOING",
                new MonsterEntry("도토링", 35, 35, 0, 0, MonsterAction.ROLL), three("ALIVE"))
                .withField(Message.INTENT_TARGET, "ts"));
        var intent = BattleReadout.intent(view).orElseThrow();
        assertEquals(List.of("ts"), intent.warned());
        assertTrue(intent.text().contains("ts에게 피해 5"));
    }

    @Test
    void livingPlayersInServerOrderThenMonster() {
        var order = BattleReadout.turnOrder(view("p3", "p3", MonsterAction.PUNCH, 0, three("DOWN")));
        assertEquals(List.of("jy", "p3", M), order.stream().map(BattleReadout.TurnSlot::key).toList());
        assertEquals(List.of(false, true, false), order.stream().map(BattleReadout.TurnSlot::current).toList());
        assertEquals(List.of(false, true, false), order.stream().map(BattleReadout.TurnSlot::self).toList());
        assertTrue(order.get(2).monster());
        assertEquals("고블린", order.get(2).name());
    }

    @Test
    void leftPlayerIsNotInOrderAndSinglePlayerStillShowsMonster() {
        assertEquals(List.of("jy", "p3", M), BattleReadout.turnOrder(view("jy", "jy", MonsterAction.PUNCH, 0, three("LEFT")))
                .stream().map(BattleReadout.TurnSlot::key).toList());
        var solo = BattleReadout.turnOrder(view("jy", "jy", MonsterAction.PUNCH, 0,
                List.of(player("jy", Character.CHIIKAWA, "ALIVE"))));
        assertEquals(List.of("jy", M), solo.stream().map(BattleReadout.TurnSlot::key).toList());
    }

    @Test
    void monsterTurnIsHighlighted() {
        var order = BattleReadout.turnOrder(view("jy", M, MonsterAction.PUNCH, 0, three("ALIVE")));
        assertTrue(order.get(order.size() - 1).current());
        assertEquals(1, order.stream().filter(BattleReadout.TurnSlot::current).count());
    }

    @Test
    void endedBattleHasNoCurrentTurnOrIntent() {
        var view = view("jy", "jy", MonsterAction.SWING, 0, three("ALIVE"));
        view.accept(Message.battleEnd("VICTORY"));
        assertTrue(BattleReadout.turnOrder(view).stream().noneMatch(BattleReadout.TurnSlot::current));
        assertTrue(BattleReadout.intent(view).isEmpty());
        // 끝난 상태가 BATTLE_STATE로 와도 마찬가지다.
        var stated = new BattleView();
        stated.accept(Message.welcome("jy"));
        stated.accept(Message.battleState(3, "", 0, "DEFEAT", new MonsterEntry("고블린", 5, 30, 0, 0, MonsterAction.PUNCH),
                three("ALIVE")));
        assertTrue(BattleReadout.turnOrder(stated).stream().noneMatch(BattleReadout.TurnSlot::current));
        assertTrue(BattleReadout.intent(stated).isEmpty());
    }

    @Test
    void areaAttackWarnsEveryLivingAlly() {
        var intent = BattleReadout.intent(view("jy", "jy", MonsterAction.QUAKE, 0, three("DOWN"))).orElseThrow();
        assertEquals(BattleReadout.Reach.ALL, intent.reach());
        assertEquals(List.of("jy", "p3"), intent.warned());
        assertEquals(8, intent.effective());
        assertEquals("다음 행동: 땅울림 · 모두에게 피해 8", intent.text());
    }

    @Test
    void storedBuffIsAddedLikeTheServer() {
        var intent = BattleReadout.intent(view("jy", "jy", MonsterAction.SWING, 3, three("ALIVE"))).orElseThrow();
        assertEquals(5, intent.base());
        assertEquals(8, intent.effective());
        assertEquals("다음 행동: 휘두르기 · 모두에게 피해 8 (기본 5 + 강화 3)", intent.text());
        assertEquals("공격 예고 8", intent.warning());
        assertEquals(List.of("다음 행동: 휘두르기 · 모두에게 피해 8 (기본 5 + 강화 3)",
                "휘두르기 · 모두에게 피해 8 (5+강화 3)", "휘두르기 · 모두에게 피해 8"), intent.texts());
    }

    @Test
    void singleAttackSaysRandomWithoutNamingOrMarking() {
        var intent = BattleReadout.intent(view("jy", "jy", MonsterAction.PUNCH, 2, three("ALIVE"))).orElseThrow();
        assertEquals(BattleReadout.Reach.RANDOM_ONE, intent.reach());
        assertTrue(intent.warned().isEmpty());
        assertEquals("다음 행동: 주먹질 · 무작위 한 명에게 피해 10 (기본 8 + 강화 2)", intent.text());
        for (String name : List.of("jy", "ts", "p3")) assertFalse(intent.text().contains(name));
    }

    @Test
    void shieldAndBuffIntentsDoNotMarkAllies() {
        var charge = BattleReadout.intent(view("jy", "jy", MonsterAction.CHARGE, 3, three("ALIVE"))).orElseThrow();
        assertEquals(BattleReadout.Reach.NONE, charge.reach());
        assertTrue(charge.warned().isEmpty());
        assertEquals("다음 행동: 힘 모으기 · 공격 안 함, 보호막 10, 다음 공격 +3", charge.text());
        var cackle = BattleReadout.intent(view("jy", "jy", MonsterAction.CACKLE, 0, three("ALIVE"))).orElseThrow();
        assertEquals("다음 행동: 낄낄대기 · 공격 안 함, 다음 공격 +3", cackle.text());
        var harden = BattleReadout.intent(view("jy", "jy", MonsterAction.HARDEN, 0, three("ALIVE"))).orElseThrow();
        assertEquals("다음 행동: 몸 굳히기 · 공격 안 함, 보호막 8", harden.text());
        // 좁을 때 줄인 글도 공격하지 않는다는 뜻(보호막·강화만)과 수치를 남긴다.
        assertEquals("힘 모으기 · 보호막 10, 다음 공격 +3", charge.texts().get(2));
        for (var intent : List.of(charge, cackle, harden)) {
            for (String text : intent.texts()) assertFalse(text.contains("피해"), text);
        }
    }

    @Test
    void noMonsterYetMeansNoIntentAndEmptyOrder() {
        var view = new BattleView();
        assertTrue(BattleReadout.intent(view).isEmpty());
        assertTrue(BattleReadout.turnOrder(view).isEmpty());
    }
}
