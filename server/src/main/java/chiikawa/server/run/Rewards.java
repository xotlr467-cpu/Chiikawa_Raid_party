package chiikawa.server.run;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** 전투 승리 보상 후보 (004 data-model 6번, research 8번). */
final class Rewards {

    static final int COUNT = 3;
    static final String PREFIX = "r";

    private Rewards() {
    }

    /**
     * 캐릭터의 카드 묶음에서 서로 다른 3종을 무작위로 고른다. 중간보스 보상은 그중 한 장을 강화된 카드로 한다(FR-018).
     * 번호는 {@code r1}~{@code r3}.
     */
    static List<ChoiceOption> offer(Character character, boolean midBoss, Random random) {
        List<CardKind> pool = new ArrayList<>(CardKind.pool(character));
        Collections.shuffle(pool, random);
        int upgraded = midBoss ? random.nextInt(COUNT) : -1;
        List<ChoiceOption> options = new ArrayList<>();
        for (int i = 0; i < COUNT; i++) {
            options.add(new ChoiceOption(PREFIX + (i + 1), new CardRef(pool.get(i), i == upgraded)));
        }
        return options;
    }
}
