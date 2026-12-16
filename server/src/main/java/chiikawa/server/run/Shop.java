package chiikawa.server.run;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.NodeKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import java.util.List;

/** 014 상점 규칙: 전투 승리 골드와 카드 가격. 순수 계산이며 Run이 부른다. */
final class Shop {

    /** 일반 전투 승리 때 연결된 사람마다 받는 골드. */
    static final int BATTLE_GOLD = 15;
    /** 중간보스 승리 때 연결된 사람마다 받는 골드. */
    static final int MID_BOSS_GOLD = 25;
    static final int BASIC_PRICE = 15;
    static final int RARE_PRICE = 25;
    static final int LEGENDARY_PRICE = 40;
    /** 강화된 카드에 더하는 값. */
    static final int UPGRADE_EXTRA = 10;

    private Shop() {
    }

    /** 이 칸의 전투에서 이기면 받는 골드. 최종보스는 판이 끝나므로 0. */
    static int goldFor(NodeKind kind) {
        return switch (kind) {
            case BATTLE, AMBUSH, ACORN_NEST, SPORE_CAVE, CHIMERA_LAIR -> BATTLE_GOLD;
            case MID_BOSS -> MID_BOSS_GOLD;
            default -> 0;
        };
    }

    static int price(CardRef card) {
        int base = switch (card.rarity()) {
            case BASIC -> BASIC_PRICE;
            case RARE -> RARE_PRICE;
            case LEGENDARY -> LEGENDARY_PRICE;
        };
        return base + (card.upgraded() ? UPGRADE_EXTRA : 0);
    }

    static List<Integer> prices(List<ChoiceOption> options) {
        return options.stream().map(option -> price(option.card())).toList();
    }
}
