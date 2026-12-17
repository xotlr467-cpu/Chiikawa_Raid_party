package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.TeamVoteKind;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** 팀 이벤트 13종의 장면 그림 경로, 색 테마, 장면 묘사 매핑. */
class EventScenesTest {
    private static String css() throws IOException {
        try (var input = EventScenesTest.class.getResourceAsStream("/window/game.css")) {
            assertNotNull(input, "game.css");
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void everyKindUsesItsOwnLowercaseJpgUnderEvents() {
        assertEquals(13, TeamVoteKind.values().length);
        for (TeamVoteKind kind : TeamVoteKind.values()) {
            assertEquals("backgrounds/events/" + kind.name().toLowerCase(Locale.ROOT) + ".jpg",
                    EventScenes.backgroundPath(kind));
        }
        assertEquals("backgrounds/events/relic.jpg", EventScenes.backgroundPath(TeamVoteKind.RELIC));
        assertEquals("backgrounds/events/ambush.jpg", EventScenes.backgroundPath(TeamVoteKind.AMBUSH));
        assertEquals("backgrounds/events/spore_cave.jpg", EventScenes.backgroundPath(TeamVoteKind.SPORE_CAVE));
        var paths = Arrays.stream(TeamVoteKind.values()).map(EventScenes::backgroundPath).toList();
        assertEquals(paths.size(), new HashSet<>(paths).size());
    }

    @Test
    void everyKindHasADistinctThemeDefinedInCss() throws IOException {
        List<String> themes = EventScenes.themeClasses();
        assertEquals(TeamVoteKind.values().length, new HashSet<>(themes).size());
        assertEquals("event-chimera_lair", EventScenes.themeClass(TeamVoteKind.CHIMERA_LAIR));
        String css = css();
        for (String theme : themes) {
            assertTrue(css.contains(".event-scene." + theme + " "), "색 테마 없음: " + theme);
            assertTrue(css.contains("." + theme + " .button.event-offer"), "카드 모양 없음: " + theme);
        }
    }

    @Test
    void everyKindHasAShortDistinctKoreanDescription() {
        var lines = new HashSet<String>();
        for (TeamVoteKind kind : TeamVoteKind.values()) {
            String line = EventScenes.description(kind);
            assertFalse(line.isBlank(), kind.name());
            assertTrue(line.length() <= 28, kind + " 묘사가 너무 김: " + line);
            assertTrue(line.codePoints().anyMatch(c -> c >= 0xAC00 && c <= 0xD7A3), kind.name());
            lines.add(line);
        }
        assertEquals(TeamVoteKind.values().length, lines.size());
    }

    @Test
    void titlesKeepKindNamesAndRelicHasItsOwn() {
        assertEquals("팀 유물 선택", EventScenes.title(TeamVoteKind.RELIC));
        assertEquals(TeamVoteKind.SPRING.title(), EventScenes.title(TeamVoteKind.SPRING));
    }

    @Test
    void oldBrokenBackgroundPathsAndUnusedStylesAreGone() throws IOException {
        String css = css();
        for (String old : List.of("relic_background", "ambush_background", ".relic-altar", ".ambush-crossroads",
                ".relic-victory", ".relic-clock", ".relic-offer", ".ambush-bypass", "choice-card.event-picked")) {
            assertFalse(css.contains(old), "남은 옛 스타일: " + old);
        }
    }

    @Test
    void packagedScenesAndRelicIconsAreReadable() throws IOException {
        var paths = new java.util.ArrayList<>(List.of("backgrounds/relic_wooden_shield.png",
                "backgrounds/relic_campfire.png", "backgrounds/relics.png"));
        for (var kind : TeamVoteKind.values()) paths.add(EventScenes.backgroundPath(kind));
        for (String path : paths) {
            try (var input = EventScenesTest.class.getResourceAsStream("/" + path)) {
                assertNotNull(input, path);
                assertNotNull(javax.imageio.ImageIO.read(input), path);
            }
        }
    }

    @Test
    void voteSummaryIsOneLine() {
        assertEquals("0표", TeamVotePane.voteSummary(false, List.of()));
        assertEquals("✓ 내 선택 · 2표 · 하치, 우사기", TeamVotePane.voteSummary(true, List.of("하치", "우사기")));
        assertFalse(TeamVotePane.voteSummary(true, List.of("a", "b", "c")).contains("\n"));
    }
}
