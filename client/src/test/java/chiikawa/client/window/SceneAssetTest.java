package chiikawa.client.window;

import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SceneAssetTest {
    @Test
    void backgroundsArePackagedAndDecodable() throws IOException {
        for (String name : List.of("workshop.jpg", "reward_background.png", "reward_meadow.png", "victory.jpg", "defeat.jpg")) {
            try (var input = getClass().getResourceAsStream("/backgrounds/" + name)) {
                assertNotNull(input, name);
                var image = ImageIO.read(input);
                assertNotNull(image, name);
                assertTrue(image.getWidth() > image.getHeight(), name);
            }
        }
    }

    @Test
    void sceneStylesArePackaged() {
        for (String name : List.of("cards.css", "workshop.css", "results.css")) {
            assertNotNull(getClass().getResource("/window/" + name), name);
        }
    }
}
