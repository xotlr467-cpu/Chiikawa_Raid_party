package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.CardRarity;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 강화 공방 배경 경로, 등급별 카드 틀 클래스, workshop.css 규칙. */
class WorkshopCardsTest {
    private static String css() throws IOException {
        try (var input = WorkshopCardsTest.class.getResourceAsStream("/window/workshop.css")) {
            assertNotNull(input, "workshop.css");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void workshopBackgroundIsTheSixteenByNineJpg() {
        assertEquals("backgrounds/workshop.jpg", WorkshopCards.BACKGROUND);
    }

    @Test
    void everyRarityHasItsOwnFrameClass() {
        assertEquals("workshop-card-basic", WorkshopCards.frameClass(CardRarity.BASIC));
        assertEquals("workshop-card-rare", WorkshopCards.frameClass(CardRarity.RARE));
        assertEquals("workshop-card-legendary", WorkshopCards.frameClass(CardRarity.LEGENDARY));
        assertEquals("workshop-card-basic", WorkshopCards.frameClass(null));
        var classes = WorkshopCards.frameClasses();
        assertEquals(CardRarity.values().length, new HashSet<>(classes).size());
    }

    @Test
    void cssDefinesEveryFrameAndWorkshopPart() throws IOException {
        String css = css();
        for (String frame : WorkshopCards.frameClasses()) {
            assertTrue(css.contains(".button.choice-card.workshop-card." + frame), "틀 색 없음: " + frame);
        }
        for (String selector : List.of(".workshop-card:hover", ".workshop-card:disabled", ".workshop-card:picked",
                ".workshop-card:focus-visible", ".workshop-energy", ".workshop-now", ".workshop-next",
                ".workshop-arrow", ".workshop-plaque", ".workshop-guide:waiting", ".workshop-screen .choice-footer")) {
            assertTrue(css.contains(selector), "규칙 없음: " + selector);
        }
    }

    @Test
    void cssLeavesTheScreenBackgroundToCode() throws IOException {
        // 작성자 CSS의 바탕이 코드로 깐 공방 그림을 덮지 않도록 화면 자체 바탕은 정하지 않는다.
        String css = css();
        assertFalse(css.contains(".workshop-screen {"), "workshop-screen 바탕 규칙이 그림을 덮음");
        assertFalse(css.contains("-fx-background-image"), "배경 그림은 코드가 깐다");
    }
}
