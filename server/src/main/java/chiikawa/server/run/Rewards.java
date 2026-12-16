package chiikawa.server.run;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** 전투 승리 보상 후보 (004 data-model 6번, research 8번). */
final class Rewards {

    static final int COUNT = 3;
    static final String PREFIX = "r";

    private Rewards() {
    }

    /**
     * 캐릭터의 카드 묶음에서 서로 다른 3종을 등급 가중치에 따라 무작위로 고른다(기본이 가장 흔하고 전설이 가장 드물다).
     * 중간보스 보상은 높은 등급 가중치가 조금 오르고, 그중 한 장을 강화된 카드로 한다(FR-018).
     * 번호는 {@code r1}~{@code r3}.
     */
    static List<ChoiceOption> offer(Character character, boolean midBoss, Random random) {
        return draw(new ArrayList<>(CardKind.pool(character)), midBoss, random);
    }

    /** 유료 갱신 시 기존 상품과 겹치지 않게 뽑는다. */
    static List<ChoiceOption> refresh(Character character, List<ChoiceOption> previous, Random random) {
        List<CardKind> pool = new ArrayList<>(CardKind.pool(character));
        previous.forEach(option -> pool.remove(option.card().kind()));
        return draw(pool, false, random);
    }

    private static List<ChoiceOption> draw(List<CardKind> pool, boolean midBoss, Random random) {
        List<CardKind> picked = new ArrayList<>();
        while (picked.size() < COUNT && !pool.isEmpty()) {
            picked.add(pool.remove(pickIndex(pool, midBoss, random)));
        }
        int upgraded = midBoss ? random.nextInt(picked.size()) : -1;
        List<ChoiceOption> options = new ArrayList<>();
        for (int i = 0; i < picked.size(); i++) {
            options.add(new ChoiceOption(PREFIX + (i + 1), new CardRef(picked.get(i), i == upgraded)));
        }
        return options;
    }

    /** 남은 후보 중 하나를 등급 가중치 비율로 고른다. */
    private static int pickIndex(List<CardKind> pool, boolean midBoss, Random random) {
        int total = 0;
        for (CardKind kind : pool) {
            total += kind.rarity().weight(midBoss);
        }
        int roll = random.nextInt(total);
        for (int i = 0; i < pool.size(); i++) {
            roll -= pool.get(i).rarity().weight(midBoss);
            if (roll < 0) {
                return i;
            }
        }
        return pool.size() - 1;
    }
}
