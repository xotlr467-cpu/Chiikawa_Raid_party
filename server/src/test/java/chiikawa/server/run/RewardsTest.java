package chiikawa.server.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRarity;
import chiikawa.common.model.Character;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RewardsTest {

    @Test
    void 캐릭터_묶음에서_서로_다른_3종을_r1부터_번호를_붙여_고른다() {
        for (Character character : Character.values()) {
            for (int seed = 0; seed < 50; seed++) {
                List<ChoiceOption> options = Rewards.offer(character, false, new Random(seed));
                assertEquals(List.of("r1", "r2", "r3"), options.stream().map(ChoiceOption::id).toList());
                Set<CardKind> kinds = new HashSet<>();
                for (ChoiceOption option : options) {
                    assertTrue(CardKind.pool(character).contains(option.card().kind()));
                    assertTrue(kinds.add(option.card().kind()));
                    assertTrue(!option.card().upgraded(), "일반 전투 보상에는 강화 카드가 없다");
                }
            }
        }
    }

    @Test
    void 중간보스_보상은_정확히_한_장이_강화된_카드이다() {
        for (int seed = 0; seed < 50; seed++) {
            List<ChoiceOption> options = Rewards.offer(Character.HACHIWARE, true, new Random(seed));
            assertEquals(1, options.stream().filter(option -> option.card().upgraded()).count());
        }
    }

    @Test
    void 새_카드도_후보에_나온다() {
        Set<CardKind> seen = new HashSet<>();
        for (int seed = 0; seed < 100; seed++) {
            Rewards.offer(Character.USAGI, false, new Random(seed)).forEach(option -> seen.add(option.card().kind()));
        }
        assertTrue(seen.contains(CardKind.YAHA));
        assertTrue(seen.contains(CardKind.RAMPAGE));
    }

    @Test
    void 등급이_높을수록_카드_한_종이_덜_나온다() {
        for (Character character : Character.values()) {
            Map<CardRarity, int[]> perKind = rarityCounts(character, false, 2000);
            assertTrue(perKind.get(CardRarity.BASIC)[0] > perKind.get(CardRarity.RARE)[0], character.name());
            assertTrue(perKind.get(CardRarity.RARE)[0] > perKind.get(CardRarity.LEGENDARY)[0], character.name());
            assertTrue(perKind.get(CardRarity.LEGENDARY)[0] > 0, character.name());
        }
    }

    @Test
    void 중간보스_보상은_전설이_더_자주_나온다() {
        for (Character character : Character.values()) {
            int normal = rarityCounts(character, false, 2000).get(CardRarity.LEGENDARY)[0];
            int midBoss = rarityCounts(character, true, 2000).get(CardRarity.LEGENDARY)[0];
            assertTrue(midBoss > normal, character.name() + " " + normal + " -> " + midBoss);
        }
    }

    /** 등급별로 카드 한 종이 평균 몇 번 나왔는지(등급 안의 종류 수로 나눈 값). */
    private static Map<CardRarity, int[]> rarityCounts(Character character, boolean midBoss, int seeds) {
        Map<CardRarity, int[]> total = new EnumMap<>(CardRarity.class);
        Map<CardRarity, Integer> kinds = new EnumMap<>(CardRarity.class);
        for (CardRarity rarity : CardRarity.values()) {
            total.put(rarity, new int[1]);
            kinds.put(rarity, 0);
        }
        CardKind.pool(character).forEach(kind -> kinds.merge(kind.rarity(), 1, Integer::sum));
        for (int seed = 0; seed < seeds; seed++) {
            for (ChoiceOption option : Rewards.offer(character, midBoss, new Random(seed))) {
                total.get(option.card().rarity())[0]++;
            }
        }
        total.forEach((rarity, count) -> count[0] = count[0] / Math.max(1, kinds.get(rarity)));
        return total;
    }
}
