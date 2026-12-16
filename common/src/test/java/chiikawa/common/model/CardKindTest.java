package chiikawa.common.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CardKindTest {

    /** data-model 3번 표: 키|이름|비용|대상|효과|설명|강화 효과|강화 설명 */
    private static final String[] TABLE = {
        "KONG|콩|1|MONSTER|DAMAGE:5:1:false|피해 5|DAMAGE:8:1:false|피해 8",
        "GUARD|막기|1|ALLY|SHIELD:6:1:false|보호막 6|SHIELD:9:1:false|보호막 9",
        "CHEER|호호|1|ALLY|HEAL:2:1:false|회복 2|HEAL:5:1:false|회복 5",
        "GUARD_ALL|다 같이 막기|2|ALL_ALLIES|SHIELD:5:1:false|아군 전원 보호막 5|SHIELD:8:1:false|아군 전원 보호막 8",
        "HIT|치기|1|MONSTER|DAMAGE:6:1:false|피해 6|DAMAGE:9:1:false|피해 9",
        "CROUCH|웅크리기|1|SELF|SHIELD:5:1:true|자신 보호막 5|SHIELD:8:1:true|자신 보호막 8",
        "BOOST|북돋기|1|ALLY|BUFF:3:1:false|강화 3|BUFF:5:1:false|강화 5",
        "HALF_HALF|반반|2|MONSTER|DAMAGE:7:1:false,SHIELD:6:1:true|피해 7, 자신 보호막 6"
            + "|DAMAGE:10:1:false,SHIELD:9:1:true|피해 10, 자신 보호막 9",
        "COMBO|연타|1|MONSTER|DAMAGE:3:2:false|피해 3 × 2번|DAMAGE:4:2:false|피해 4 × 2번",
        "SCRATCH|할퀴기|1|MONSTER|DAMAGE:6:1:false|피해 6|DAMAGE:9:1:false|피해 9",
        "DODGE|피하기|1|SELF|SHIELD:6:1:true|자신 보호막 6|SHIELD:9:1:true|자신 보호막 9",
        "FLURRY|난타|2|MONSTER|DAMAGE:4:3:false|피해 4 × 3번|DAMAGE:5:3:false|피해 5 × 3번",
        "URA|우라!|0|SELF|GAIN_ENERGY:1:1:true,LOSE_HP:1:1:true|기력 +1, 자신 HP 1 잃음"
            + "|GAIN_ENERGY:2:1:true,LOSE_HP:1:1:true|기력 +2, 자신 HP 1 잃음",
        // 보상 전용 카드: 희귀·전설 특수 효과는 마지막에 붙고 강화해도 그대로이다.
        "TEARY_PUNCH|울먹 펀치|1|MONSTER|DAMAGE:4:1:false,SHIELD:3:1:true,HEAL:2:1:true|피해 4, 자신 보호막 3, 자신 회복 2"
            + "|DAMAGE:7:1:false,SHIELD:6:1:true,HEAL:2:1:true|피해 7, 자신 보호막 6, 자신 회복 2",
        "CHEER_SONG|응원가|2|ALL_ALLIES|HEAL:3:1:false,GAIN_ENERGY:1:1:true|아군 전원 회복 3, 기력 +1"
            + "|HEAL:6:1:false,GAIN_ENERGY:1:1:true|아군 전원 회복 6, 기력 +1",
        "BIG_HIT|힘껏 치기|2|MONSTER|DAMAGE:12:1:false,SHIELD:3:1:true|피해 12, 자신 보호막 3"
            + "|DAMAGE:15:1:false,SHIELD:3:1:true|피해 15, 자신 보호막 3",
        "RALLY|다 같이 힘내|2|ALL_ALLIES|BUFF:2:1:false,GAIN_ENERGY:1:1:true|아군 전원 강화 2, 기력 +1"
            + "|BUFF:4:1:false,GAIN_ENERGY:1:1:true|아군 전원 강화 4, 기력 +1",
        "YAHA|야하!|0|MONSTER|DAMAGE:3:1:false,SHIELD:2:1:true|피해 3, 자신 보호막 2"
            + "|DAMAGE:6:1:false,SHIELD:2:1:true|피해 6, 자신 보호막 2",
        "RAMPAGE|날뛰기|2|MONSTER|DAMAGE:5:3:false,GAIN_ENERGY:1:1:true|피해 5 × 3번, 기력 +1"
            + "|DAMAGE:6:3:false,GAIN_ENERGY:1:1:true|피해 6 × 3번, 기력 +1",
    };

    @Test
    void 카드_19종이_표와_같다() {
        assertEquals(TABLE.length, CardKind.values().length);
        for (String row : TABLE) {
            String[] f = row.split("\\|");
            CardKind card = CardKind.valueOf(f[0]);
            assertEquals(f[1], card.displayName(), f[0]);
            assertEquals(Integer.parseInt(f[2]), card.cost(), f[0]);
            assertEquals(f[3], card.target().name(), f[0]);
            assertEquals(f[4], effects(card.effects()), f[0]);
            assertEquals(f[5], card.description(), f[0]);
            assertEquals(f[6], effects(card.upgradedEffects()), f[0]);
            assertEquals(f[7], card.upgradedDescription(), f[0]);
            assertThrows(UnsupportedOperationException.class, () -> card.effects().clear());
            assertThrows(UnsupportedOperationException.class, () -> card.upgradedEffects().clear());
        }
    }

    @Test
    void 캐릭터마다_카드_묶음은_표의_행이고_겹치지_않는다() {
        assertEquals(List.of(CardKind.KONG, CardKind.GUARD, CardKind.CHEER, CardKind.GUARD_ALL,
                CardKind.TEARY_PUNCH, CardKind.CHEER_SONG), CardKind.pool(Character.CHIIKAWA));
        assertEquals(List.of(CardKind.HIT, CardKind.CROUCH, CardKind.BOOST, CardKind.HALF_HALF,
                CardKind.BIG_HIT, CardKind.RALLY), CardKind.pool(Character.HACHIWARE));
        assertEquals(List.of(CardKind.COMBO, CardKind.SCRATCH, CardKind.DODGE, CardKind.FLURRY,
                CardKind.URA, CardKind.YAHA, CardKind.RAMPAGE), CardKind.pool(Character.USAGI));
        Set<CardKind> all = new HashSet<>();
        for (Character character : Character.values()) {
            List<CardKind> pool = CardKind.pool(character);
            for (CardKind kind : pool) {
                assertTrue(all.add(kind), kind.name());
            }
        }
        assertEquals(CardKind.values().length, all.size());
    }

    @Test
    void 캐릭터_HP는_002와_같다() {
        assertEquals(40, Character.CHIIKAWA.maxHp());
        assertEquals(35, Character.HACHIWARE.maxHp());
        assertEquals(30, Character.USAGI.maxHp());
    }

    @Test
    void 시작_덱_카드는_기본이고_보상_전용은_캐릭터마다_희귀_하나_전설_하나() {
        Set<CardKind> rewardOnly = Set.of(CardKind.TEARY_PUNCH, CardKind.CHEER_SONG, CardKind.BIG_HIT,
                CardKind.RALLY, CardKind.YAHA, CardKind.RAMPAGE);
        for (CardKind card : CardKind.values()) {
            if (!rewardOnly.contains(card)) {
                assertEquals(CardRarity.BASIC, card.rarity(), card.name());
                assertTrue(card.specialEffects().isEmpty(), card.name());
                assertEquals("", card.specialDescription(), card.name());
            } else {
                assertTrue(card.rarity().special(), card.name());
                assertFalse(card.specialEffects().isEmpty(), card.name());
                assertTrue(card.description().endsWith(", " + card.specialDescription()), card.name());
            }
        }
        for (Character character : Character.values()) {
            List<CardRarity> special = CardKind.pool(character).stream()
                    .map(CardKind::rarity).filter(CardRarity::special).sorted().toList();
            assertEquals(List.of(CardRarity.RARE, CardRarity.LEGENDARY), special, character.name());
        }
    }

    @Test
    void 특수_효과는_v1부터_v3까지_그대로_붙는다() {
        for (CardKind card : CardKind.values()) {
            for (int level = 1; level <= CardRef.MAX_LEVEL; level++) {
                CardRef ref = new CardRef(card, level);
                List<CardEffect> effects = ref.effects();
                List<CardEffect> tail = effects.subList(effects.size() - card.specialEffects().size(), effects.size());
                assertEquals(card.specialEffects(), tail, card.name() + " v" + level);
                assertEquals(card.rarity(), ref.rarity());
                if (!card.specialDescription().isEmpty()) {
                    assertTrue(ref.description().endsWith(", " + card.specialDescription()), ref.description());
                }
            }
        }
        assertEquals("피해 7 × 3번, 기력 +1", new CardRef(CardKind.RAMPAGE, 3).description());
        assertEquals("피해 18, 자신 보호막 3", new CardRef(CardKind.BIG_HIT, 3).description());
    }

    @Test
    void 등급_표시와_가중치() {
        assertEquals(List.of("기본", "희귀", "전설"),
                java.util.Arrays.stream(CardRarity.values()).map(CardRarity::displayName).toList());
        assertFalse(CardRarity.BASIC.special());
        assertEquals("rarity-legendary", CardRarity.LEGENDARY.styleClass());
        for (boolean midBoss : new boolean[] {false, true}) {
            assertTrue(CardRarity.BASIC.weight(midBoss) > CardRarity.RARE.weight(midBoss));
            assertTrue(CardRarity.RARE.weight(midBoss) > CardRarity.LEGENDARY.weight(midBoss));
        }
    }

    @Test
    void 설명은_비어_있지_않다() {
        for (CardKind card : CardKind.values()) {
            assertFalse(card.description().isBlank());
        }
    }

    private static String effects(List<CardEffect> effects) {
        return String.join(",", effects.stream().map(effect ->
                effect.kind() + ":" + effect.amount() + ":" + effect.hits() + ":" + effect.onSelf()).toList());
    }
}
