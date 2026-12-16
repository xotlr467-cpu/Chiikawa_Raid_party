package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.EffectKind;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.Message;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static chiikawa.client.window.WindowBattleFixtures.*;
import static chiikawa.common.protocol.BattleEntries.MONSTER_TARGET;
import static org.junit.jupiter.api.Assertions.*;

class AttackApproachTest {
    @Test void everyDamageCardIncludingUpgradesApproachesTheMonsterAndSupportStaysPut() {
        for (var character : Character.values()) {
            for (var kind : CardKind.pool(character)) {
                for (boolean upgraded : List.of(false, true)) {
                    var card = new CardRef(kind, upgraded);
                    boolean damages = card.effects().stream().anyMatch(e -> e.kind() == EffectKind.DAMAGE);
                    var approach = AttackApproach.from(Message.battleLog("jy", card.key(), List.of()));
                    assertEquals(damages ? Optional.of(new AttackApproach("jy", List.of(MONSTER_TARGET))) : Optional.empty(),
                            approach, card.key());
                }
            }
        }
    }

    @Test void shieldedOrZeroDamageAttackStillApproaches() {
        var blocked = List.of(new EffectEntry(MONSTER_TARGET, "BLOCKED", 5));
        assertTrue(AttackApproach.from(Message.battleLog("jy", "KONG", blocked)).isPresent());
        assertTrue(AttackApproach.from(Message.battleLog("jy", "KONG", List.of())).isPresent());
        // 몬스터의 한 명 공격이 보호막에 모두 막혀도 그 사람에게 다가간다.
        assertEquals(Optional.of(new AttackApproach(MONSTER_TARGET, List.of("ts"))),
                AttackApproach.from(Message.battleLog(MONSTER_TARGET, "PUNCH", List.of(new EffectEntry("ts", "BLOCKED", 8)))));
    }

    @Test void monsterAllAttackIsOneApproachToTheWholeGroup() {
        var effects = List.of(new EffectEntry("a", "BLOCKED", 2), new EffectEntry("a", "DAMAGE", 3),
                new EffectEntry("b", "DAMAGE", 5), new EffectEntry("c", "BLOCKED", 5));
        assertEquals(Optional.of(new AttackApproach(MONSTER_TARGET, List.of("a", "b", "c"))),
                AttackApproach.from(Message.battleLog(MONSTER_TARGET, "SWING", effects)));
    }

    @Test void monsterShieldAndBuffActionsAndNonCardsDoNotMove() {
        for (var action : MonsterAction.values()) {
            if (action.damageOne() > 0 || action.damageAll() > 0) continue;
            var effects = List.of(new EffectEntry(MONSTER_TARGET, "SHIELD", 8));
            assertTrue(AttackApproach.from(Message.battleLog(MONSTER_TARGET, action.name(), effects)).isEmpty(), action.name());
        }
        for (var action : List.of("TIMEOUT", "DOWN", "LEFT")) {
            assertTrue(AttackApproach.from(Message.battleLog("jy", action, List.of())).isEmpty());
        }
        assertTrue(AttackApproach.from(Message.battleLog("jy", "URA", List.of(new EffectEntry("jy", "LOSE_HP", 2)))).isEmpty());
        assertTrue(AttackApproach.from(Message.chatMessage("jy", "hi")).isEmpty());
    }

    @Test void travelStopsInFrontOfTheTargetFromEitherSideAndNeverBacksAway() {
        // 플레이어(0~130)가 오른쪽 몬스터(600~790)로: 130 너비의 25%만큼 겹친다.
        assertEquals(600 + 32.5 - 130, AttackApproach.travel(0, 130, 600, 790, 190), 1e-9);
        // 몬스터(600~790)가 왼쪽 무리(0~400)로: 무리의 오른쪽 끝에 선다.
        assertEquals(400 - 47.5 - 600, AttackApproach.travel(600, 790, 0, 400, 400), 1e-9);
        // 세 명 무리(0~400, 한 명 130): 무리 너비가 아니라 한 명 너비로 겹친다.
        assertEquals(400 - 32.5 - 600, AttackApproach.travel(600, 790, 0, 400, 130), 1e-9);
        assertEquals(0, AttackApproach.travel(0, 130, 90, 300, 210));
        assertEquals(0, AttackApproach.travel(200, 330, 0, 250, 250));
        assertEquals(0, AttackApproach.travel(0, 0, 100, 200, 100));
    }

    @Test void monsterTravelKeepsTheGapFromTheWholePartysRightEdge() {
        // 몬스터 왼쪽 600, 파티(다운 포함) 오른쪽 끝 400, 간격 20: 420까지 왼쪽으로 180 이동.
        assertEquals(-180, AttackApproach.monsterTravel(600, 400, 20), 1e-9);
        // 간격 0이면 파티 오른쪽 끝에 정확히 맞닿는다.
        assertEquals(-200, AttackApproach.monsterTravel(600, 400, 0), 1e-9);
        // 이동 후 왼쪽 끝은 언제나 파티 오른쪽 끝 + 간격.
        assertEquals(400 + 35, 700 + AttackApproach.monsterTravel(700, 400, 35), 1e-9);
    }

    @Test void monsterTravelIsZeroWhenTooNarrowAndNeverMovesRight() {
        assertEquals(0, AttackApproach.monsterTravel(420, 400, 20)); // 딱 간격만큼 떨어져 있음
        assertEquals(0, AttackApproach.monsterTravel(410, 400, 20)); // 간격보다 좁음
        assertEquals(0, AttackApproach.monsterTravel(300, 400, 20)); // 이미 파티와 겹침
    }

    @Test void monsterTravelTreatsNegativeGapAsZeroAndIgnoresInvalidInput() {
        // 음수 간격이어도 파티 안으로 파고들지 않는다.
        assertEquals(-200, AttackApproach.monsterTravel(600, 400, -50), 1e-9);
        assertEquals(0, AttackApproach.monsterTravel(Double.NaN, 400, 20));
        assertEquals(0, AttackApproach.monsterTravel(600, Double.NaN, 20));
        assertEquals(0, AttackApproach.monsterTravel(600, 400, Double.NaN));
        assertEquals(0, AttackApproach.monsterTravel(600, Double.NEGATIVE_INFINITY, 20));
    }

    @Test void holdEndsTheReturnWithTheAttackGifWithinBounds() {
        assertEquals(840 - AttackApproach.BACK_MS, AttackApproach.hold(840));
        assertEquals(AttackApproach.HOLD_MS, AttackApproach.hold(0)); // 그림 없음
        assertEquals(AttackApproach.HOLD_MAX_MS, AttackApproach.hold(5000));
        assertTrue(AttackApproach.OUT_MS + AttackApproach.HOLD_MAX_MS + AttackApproach.BACK_MS <= 1100);
    }

    @Test void approachesAreConsumedOnceAndDiscardedOnNewBattleOrDisconnect() {
        var session = new GameSession(new Outbox() {
            public void connect(String host, int port, Message first) {}
            public void send(Message message) {}
            public void close() {}
        });
        session.accept(Message.welcome("jy"));
        session.accept(Message.battleState(1, "jy", 60000, "ONGOING", MONSTER, List.of(player("jy", 40, 0, 3, "ALIVE"))));
        session.accept(Message.battleLog("jy", "KONG", List.of(new EffectEntry(MONSTER_TARGET, "DAMAGE", 5))));
        session.accept(Message.battleLog("jy", "CHEER", List.of(new EffectEntry("jy", "HEAL", 4))));
        assertEquals(List.of(new AttackApproach("jy", List.of(MONSTER_TARGET))), session.takeApproaches());
        assertTrue(session.takeApproaches().isEmpty());
        session.accept(Message.battleLog("jy", "KONG", List.of()));
        session.accept(Message.runLog(chiikawa.common.protocol.RunEntries.LogEvent.MOVE, "f1n1", "BATTLE"));
        assertTrue(session.takeApproaches().isEmpty());
        session.accept(Message.battleLog("jy", "KONG", List.of()));
        session.disconnected();
        assertTrue(session.takeApproaches().isEmpty());
    }
}
