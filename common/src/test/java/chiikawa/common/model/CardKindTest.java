package chiikawa.common.model;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CardKindTest {
    @Test void allThirteenCardsMatchSpecificationIncludingEffectOrder() {
        String[] expected = {
            "KONG|콩|1|MONSTER|DAMAGE:5:1:false", "GUARD|막기|1|ALLY|SHIELD:6:1:false",
            "CHEER|호호|1|ALLY|HEAL:4:1:false", "GUARD_ALL|다 같이 막기|2|ALL_ALLIES|SHIELD:5:1:false",
            "HIT|치기|1|MONSTER|DAMAGE:6:1:false", "CROUCH|웅크리기|1|SELF|SHIELD:5:1:true",
            "BOOST|북돋기|1|ALLY|BUFF:3:1:false", "HALF_HALF|반반|2|MONSTER|DAMAGE:7:1:false,SHIELD:5:1:true",
            "COMBO|연타|1|MONSTER|DAMAGE:3:2:false", "SCRATCH|할퀴기|1|MONSTER|DAMAGE:6:1:false",
            "DODGE|피하기|1|SELF|SHIELD:4:1:true", "FLURRY|난타|2|MONSTER|DAMAGE:4:3:false",
            "URA|우라!|0|SELF|GAIN_ENERGY:1:1:true,LOSE_HP:2:1:true"
        };
        assertEquals(expected.length, CardKind.values().length);
        for (String row : expected) {
            String[] fields = row.split("\\|");
            CardKind card = CardKind.valueOf(fields[0]);
            assertEquals(fields[1], card.displayName());
            assertEquals(Integer.parseInt(fields[2]), card.cost());
            assertEquals(fields[3], card.target().name());
            assertEquals(fields[4], String.join(",", card.effects().stream().map(effect ->
                effect.kind()+":"+effect.amount()+":"+effect.hits()+":"+effect.onSelf()).toList()));
            assertFalse(card.description().isBlank());
            assertThrows(UnsupportedOperationException.class, () -> card.effects().clear());
        }
    }
    @Test void characterHealthAndMonsterIntentsMatchSpecification() {
        assertEquals(40, Character.CHIIKAWA.maxHp());
        assertEquals(35, Character.HACHIWARE.maxHp());
        assertEquals(30, Character.USAGI.maxHp());
        assertEquals(List.of("할퀴기", "휩쓸기", "웅크리기"),
            java.util.Arrays.stream(MonsterAction.values()).map(MonsterAction::displayName).toList());
        assertEquals("한 명에게 피해 8", MonsterAction.CLAW.description());
        assertEquals("모두에게 피해 5", MonsterAction.SWEEP.description());
        assertEquals("보호막 10, 다음 공격 +3", MonsterAction.HUNKER.description());
    }
}
