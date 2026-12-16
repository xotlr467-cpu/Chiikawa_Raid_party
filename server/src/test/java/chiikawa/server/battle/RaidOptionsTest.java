package chiikawa.server.battle;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.Difficulty;
import chiikawa.common.model.MonsterKind;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RaidOptionsTest {
    private BattlePlayer player(Character character) {
        return new BattlePlayer("나", character, new CardPile(List.of(), new Random(1)));
    }

    @Test void difficultyScalesOnlyEnemyHpForAllPartySizes() {
        for (var kind : MonsterKind.values()) {
            for (int count = 1; count <= 3; count++) {
                int base = kind.maxHp(count);
                for (var level : Difficulty.values()) {
                    var enemy = Monster.of(kind, count, level);
                    assertEquals(Math.round(base * level.hpPercent() / 100.0), enemy.maxHp());
                    assertEquals(enemy.maxHp(), enemy.hp());
                }
            }
        }
    }

    @Test void lowHpShieldStacksAtHalfHp() {
        var player = player(Character.CHIIKAWA);
        player.setShield(5);
        player.setHp(21);
        player.applyRoundStartPassive();
        assertEquals(5, player.shield());
        player.setHp(20);
        player.applyRoundStartPassive();
        assertEquals(8, player.shield());
    }

    @Test void extraEnergyOnlyOnFirstTurn() {
        var player = player(Character.HACHIWARE);
        player.startTurn();
        assertEquals(4, player.energy());
        player.endTurn();
        player.startTurn();
        assertEquals(3, player.energy());
    }

    @Test void onlyThirdAttackGetsBonusOnEveryHitAndInPreview() {
        var player = player(Character.USAGI);
        var enemy = Monster.of(MonsterKind.ANOKO, 3);
        player.startTurn();
        EffectResolver.resolve(CardKind.KONG, player, List.of(), enemy);
        EffectResolver.resolve(CardKind.GUARD, player, List.of(player), enemy);
        assertEquals(0, player.toEntry().buff());
        EffectResolver.resolve(CardKind.KONG, player, List.of(), enemy);
        assertEquals(3, player.toEntry().buff());
        int before = enemy.hp();
        EffectResolver.resolve(CardKind.COMBO, player, List.of(), enemy);
        assertEquals(before - 12, enemy.hp());
        assertEquals(0, player.toEntry().buff());
        EffectResolver.resolve(CardKind.COMBO, player, List.of(), enemy);
        assertEquals(before - 18, enemy.hp());
        player.endTurn();
        player.startTurn();
        assertEquals(0, player.countAttackCard());
        assertEquals(0, player.countAttackCard());
        assertEquals(3, player.countAttackCard());
    }
}
