package chiikawa.client.window;

import chiikawa.common.model.Character;
import java.util.Locale;

enum CharacterMotion {
    IDLE, ATTACK, HIT, SUPPORT, VICTORY;

    String path(Character character) {
        return "images/characters/" + character.name() + "/" + name().toLowerCase(Locale.ROOT) + ".gif";
    }
}
