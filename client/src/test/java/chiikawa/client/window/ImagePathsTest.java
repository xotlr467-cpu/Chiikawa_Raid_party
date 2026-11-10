package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ImagePathsTest {

    @Test
    void charactersUseTheirKeyName() {
        assertEquals("images/characters/CHIIKAWA.png", ImagePaths.character(Character.CHIIKAWA));
        assertEquals("images/characters/HACHIWARE.png", ImagePaths.character(Character.HACHIWARE));
        assertEquals("images/characters/USAGI.png", ImagePaths.character(Character.USAGI));
    }

    @Test
    void monsterHasOneImage() {
        assertEquals("images/monster/BIG_MONSTER.png", ImagePaths.monster());
    }

    @Test void monstersUseTheirKindKey() {
        for (var kind : chiikawa.common.model.MonsterKind.values()) {
            assertEquals("images/monster/" + kind.name() + ".png", ImagePaths.monster(kind));
        }
    }

    @Test
    void cardsUseTheirKeyName() {
        assertEquals("images/cards/KONG.png", ImagePaths.card(CardKind.KONG));
        assertEquals("images/cards/URA.png", ImagePaths.card(CardKind.URA));
    }

    @Test
    void everyCharacterAndCardHasItsOwnPath() {
        Set<String> paths = new HashSet<>();
        Arrays.stream(Character.values()).map(ImagePaths::character).forEach(paths::add);
        Arrays.stream(CardKind.values()).map(ImagePaths::card).forEach(paths::add);

        assertEquals(Character.values().length + CardKind.values().length, paths.size());
    }
}
