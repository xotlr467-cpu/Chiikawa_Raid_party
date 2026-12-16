package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;

/** 키 이름 → 자원 안의 그림 경로 (data-model 6번). 파일을 읽는 일은 ImageCatalog가 한다. */
public final class ImagePaths {
    private ImagePaths() {}

    public static String character(Character character) {
        return "images/characters/" + character.name() + ".png";
    }

    public static String monster() {
        return "images/monster/BIG_MONSTER.png";
    }

    public static String monster(chiikawa.common.model.MonsterKind kind) {
        return "images/monster/" + kind.name() + ".png";
    }

    // expansion.png의 행 순서. 기존 카드는 개별 파일을 유지한다.
    private static final java.util.List<CardKind> TILES = java.util.List.of(
            CardKind.RICE_BALL, CardKind.COURAGE, CardKind.TEARS, CardKind.PROTECT, CardKind.HEART,
            CardKind.PLAN, CardKind.STRIKE, CardKind.SONG, CardKind.FOCUS, CardKind.FRIENDSHIP,
            CardKind.CARROT, CardKind.URYAYA, CardKind.SPIN, CardKind.FRENZY, CardKind.FINISH);

    static int tile(CardKind kind) { return TILES.indexOf(kind); }

    public static String card(CardKind kind) {
        if (tile(kind) >= 0) return "images/cards/expansion.png";
        return "images/cards/" + kind.name() + ".png";
    }
}
