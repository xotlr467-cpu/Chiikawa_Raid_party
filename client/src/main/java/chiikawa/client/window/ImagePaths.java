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

    public static String card(CardKind kind) {
        return "images/cards/" + kind.name() + ".png";
    }
}
