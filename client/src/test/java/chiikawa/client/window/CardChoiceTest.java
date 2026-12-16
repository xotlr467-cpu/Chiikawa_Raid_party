package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.TargetKind;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static chiikawa.client.window.WindowBattleFixtures.*;

class CardChoiceTest {
    @Test void upgradedHandUsesUpgradedNameAndDescription() {
        var battle=view("jy","jy","ONGOING",List.of(player("jy",40,0,3,"ALIVE")),List.of());
        var card=new chiikawa.common.model.CardRef(CardKind.KONG,true);
        var choice=CardChoice.from(new HandCard("c3",card),battle);
        assertEquals(card.displayName(),choice.name());
        assertEquals(card.description(),choice.description());
        assertEquals(card.cost(),choice.cost());
    }
    @Test void allCardMetadataAndTargetRequirementsComeFromCommonDefinitions() {
        for (CardKind kind : CardKind.values()) {
            HandCard card=new HandCard("c7",kind);
            var battle=view("jy","jy","ONGOING",List.of(player("jy",40,0,3,"ALIVE")),List.of(card));
            var choice=CardChoice.from(card,battle);
            assertEquals("c7",choice.id()); assertEquals(kind,choice.kind());
            assertEquals(kind.displayName(),choice.name()); assertEquals(kind.cost(),choice.cost());
            assertEquals(kind.description(),choice.description());
            assertEquals(kind.target()==TargetKind.ALLY,choice.needsTarget());
            assertTrue(choice.usable()); assertFalse(choice.dimmed());
        }
    }

    @Test void notEnoughEnergyDimsButDoesNotBlockOwnTurnAndZeroCostStaysBright() {
        var battle=view("jy","jy","ONGOING",List.of(player("jy",40,0,0,"ALIVE")),List.of());
        var costly=CardChoice.from(new HandCard("c1",CardKind.COMBO),battle);
        assertTrue(costly.dimmed()); assertTrue(costly.usable());
        var free=CardChoice.from(new HandCard("c2",CardKind.URA),battle);
        assertFalse(free.dimmed()); assertTrue(free.usable());
        var exact=view("jy","jy","ONGOING",List.of(player("jy",40,0,1,"ALIVE")),List.of());
        assertFalse(CardChoice.from(new HandCard("c1",CardKind.COMBO),exact).dimmed());
    }

    private static chiikawa.client.BattleView buffed(int buff) {
        var me=new chiikawa.common.protocol.BattleEntries.BattlePlayerEntry("jy",chiikawa.common.model.Character.USAGI,
                30,30,0,buff,3,5,5,0,"ALIVE");
        return view("jy","jy","ONGOING",List.of(me),List.of());
    }

    @Test void attackPreviewWithoutBuffShowsBaseDamageBeforeDefense() {
        var choice=CardChoice.from(new HandCard("c1",CardKind.KONG),buffed(0));
        assertEquals(5,choice.expectedDamage());
        assertEquals(java.util.Optional.of("예상 5"),choice.damageBadge());
        assertEquals("방어 전",choice.damageNote());
        assertEquals(java.util.Optional.of("예상 피해 5 (몬스터 보호막 적용 전)"),choice.damageDetail());
    }

    @Test void attackPreviewAddsOwnBuffToEveryHit() {
        var single=CardChoice.from(new HandCard("c1",CardKind.KONG),buffed(3));
        assertEquals(8,single.expectedDamage());
        assertEquals(java.util.Optional.of("예상 8"),single.damageBadge());
        assertEquals("방어 전 · 강화+3",single.damageNote());
        assertTrue(single.damageDetail().orElseThrow().contains("내 강화 +3 포함"));

        var combo=CardChoice.from(new HandCard("c2",CardKind.COMBO),buffed(2));
        assertEquals(10,combo.expectedDamage(),"(3+2)×2");
        assertEquals(java.util.Optional.of("예상 5×2=10"),combo.damageBadge());
    }

    @Test void attackPreviewFollowsCardLevelAndIgnoresSideEffects() {
        var flurry=CardChoice.from(new HandCard("c1",new chiikawa.common.model.CardRef(CardKind.FLURRY,2)),buffed(0));
        assertEquals(java.util.Optional.of("예상 5×3=15"),flurry.damageBadge());

        var maxHalf=new chiikawa.common.model.CardRef(CardKind.HALF_HALF,chiikawa.common.model.CardRef.MAX_LEVEL);
        var half=CardChoice.from(new HandCard("c2",maxHalf),buffed(1));
        assertEquals(maxHalf.level(),half.card().level());
        assertEquals(14,half.expectedDamage(),"피해 7+3+3, 강화 1. 보호막은 넣지 않는다");
        assertEquals(maxHalf.description(),half.description(),"부가 효과 설명은 그대로");
    }

    @Test void nonAttackCardsHaveNoPreview() {
        for (CardKind kind : List.of(CardKind.GUARD,CardKind.GUARD_ALL,CardKind.CHEER,CardKind.BOOST,CardKind.URA,CardKind.DODGE)) {
            var choice=CardChoice.from(new HandCard("c1",kind),buffed(3));
            assertEquals(0,choice.expectedDamage(),kind.name());
            assertTrue(choice.damageBadge().isEmpty(),kind.name());
            assertTrue(choice.damageDetail().isEmpty(),kind.name());
        }
    }

    @Test void otherTurnDownLeftEndedOrMissingPlayerCannotUseCards() {
        HandCard card=new HandCard("c1",CardKind.GUARD);
        assertFalse(CardChoice.from(card,view("jy","ts","ONGOING",List.of(player("jy",40,0,3,"ALIVE")),List.of())).usable());
        for(String state:List.of("DOWN","LEFT")) {
            var choice=CardChoice.from(card,view("jy","jy","ONGOING",List.of(player("jy",0,0,3,state)),List.of()));
            assertFalse(choice.usable()); assertFalse(choice.dimmed());
        }
        for(String result:List.of("VICTORY","DEFEAT")) {
            assertFalse(CardChoice.from(card,view("jy","jy",result,List.of(player("jy",40,0,3,"ALIVE")),List.of())).usable());
        }
        assertFalse(CardChoice.from(card,view("jy","jy","ONGOING",List.of(player("ts",40,0,3,"ALIVE")),List.of())).usable());
        assertFalse(CardChoice.from(card,new chiikawa.client.BattleView()).usable());
    }
}
