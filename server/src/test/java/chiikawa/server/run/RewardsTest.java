package chiikawa.server.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import java.util.HashSet;
import java.util.List;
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
}
