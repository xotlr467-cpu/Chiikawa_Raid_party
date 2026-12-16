package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.EffectKind;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.Message;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.common.protocol.BattleEntries.MONSTER_TARGET;

class CharacterMotionTest {
    @Test void allCharacterCardsIncludingUpgradesHaveCorrectActorMotion() {
        for (var character : Character.values()) {
            for (var kind : CardKind.pool(character)) {
                for (boolean upgraded : List.of(false, true)) {
                    var card = new CardRef(kind, upgraded);
                    CharacterMotion expected = kind == CardKind.CARROT ? null : card.effects().stream().anyMatch(e -> e.kind() == EffectKind.DAMAGE)
                            ? CharacterMotion.ATTACK
                            : card.effects().stream().anyMatch(e -> e.kind() == EffectKind.HEAL || e.kind() == EffectKind.BUFF)
                            ? CharacterMotion.SUPPORT : null;
                    var events = MotionEvent.from(Message.battleLog("jy", card.key(), List.of()));
                    assertEquals(expected == null ? List.of() : List.of(new MotionEvent("jy", expected)), events, card.key());
                    if (character == Character.USAGI) assertNotEquals(CharacterMotion.SUPPORT, expected);
                }
            }
        }
    }

    @Test void monsterHitsAreDeduplicatedForOneTwoThreePlayersAndExcludeBlockedAndZeroDamage() {
        for (int count = 1; count <= 3; count++) {
            var effects = new java.util.ArrayList<EffectEntry>();
            var expected = new java.util.ArrayList<MotionEvent>();
            for (int i = 1; i <= count; i++) {
                effects.add(new EffectEntry("p" + i, "DAMAGE", 4));
                effects.add(new EffectEntry("p" + i, "DAMAGE", 4));
                expected.add(new MotionEvent("p" + i, CharacterMotion.HIT));
            }
            effects.add(new EffectEntry("blocked", "BLOCKED", 8));
            effects.add(new EffectEntry("zero", "DAMAGE", 0));
            effects.add(new EffectEntry(MONSTER_TARGET, "DAMAGE", 5));
            expected.addFirst(new MotionEvent(MONSTER_TARGET, CharacterMotion.ATTACK));
            expected.add(new MotionEvent(MONSTER_TARGET, CharacterMotion.HIT));
            assertEquals(expected, MotionEvent.from(Message.battleLog(MONSTER_TARGET, "SWORD", effects)));
        }
    }

    @Test void uraSelfDamageTimeoutAndRejectDoNotAnimate() {
        assertTrue(MotionEvent.from(Message.battleLog("jy", "URA", List.of(new EffectEntry("jy", "LOSE_HP", 2)))).isEmpty());
        for (var action : List.of("TIMEOUT", "DOWN", "LEFT")) {
            assertTrue(MotionEvent.from(Message.battleLog("jy", action, List.of())).isEmpty());
        }
        assertTrue(MotionEvent.from(Message.chatMessage("jy", "hi")).isEmpty());
        assertTrue(MotionEvent.from(Message.play("c1")).isEmpty());
    }

    @Test void pathsMatchFourteenUserAssets() {
        assertEquals("images/characters/CHIIKAWA/idle.gif", CharacterMotion.IDLE.path(Character.CHIIKAWA));
        assertEquals("images/characters/HACHIWARE/support.gif", CharacterMotion.SUPPORT.path(Character.HACHIWARE));
        assertEquals("images/characters/USAGI/victory.gif", CharacterMotion.VICTORY.path(Character.USAGI));
    }
}
