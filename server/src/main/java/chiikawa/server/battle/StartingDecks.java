package chiikawa.server.battle;

import static chiikawa.common.model.CardKind.BOOST;
import static chiikawa.common.model.CardKind.CHEER;
import static chiikawa.common.model.CardKind.COMBO;
import static chiikawa.common.model.CardKind.CROUCH;
import static chiikawa.common.model.CardKind.DODGE;
import static chiikawa.common.model.CardKind.FLURRY;
import static chiikawa.common.model.CardKind.GUARD;
import static chiikawa.common.model.CardKind.GUARD_ALL;
import static chiikawa.common.model.CardKind.HALF_HALF;
import static chiikawa.common.model.CardKind.HIT;
import static chiikawa.common.model.CardKind.KONG;
import static chiikawa.common.model.CardKind.SCRATCH;
import static chiikawa.common.model.CardKind.URA;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import java.util.List;

/** 캐릭터별 시작 덱. 장수는 spec.md "카드와 몬스터 기준값" 표를 따른다. */
final class StartingDecks {

    private StartingDecks() {
    }

    static List<CardKind> of(Character character) {
        return switch (character) {
            case CHIIKAWA -> List.of(KONG, KONG, KONG, GUARD, GUARD, GUARD, GUARD, CHEER, CHEER, GUARD_ALL);
            case HACHIWARE -> List.of(HIT, HIT, HIT, HIT, CROUCH, CROUCH, CROUCH, BOOST, BOOST, HALF_HALF);
            case USAGI -> List.of(COMBO, COMBO, COMBO, COMBO, SCRATCH, SCRATCH, DODGE, DODGE, FLURRY, URA);
        };
    }
}
