package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 화면에 무엇을 보일지 정하는 판단 클래스는 JavaFX를 모르고 JUnit으로만 시험한다 (research 6번). */
class WindowRulesTest {
    private static final Path SOURCES = Path.of("src", "main", "java", "chiikawa", "client");

    /** 아직 만들지 않은 파일은 건너뛰고, 생기면 자동으로 검사한다. */
    private static final List<Path> LOGIC_CLASSES = List.of(
            Path.of("window", "ScreenState.java"),
            Path.of("window", "Notice.java"),
            Path.of("window", "Outbox.java"),
            Path.of("window", "GameSession.java"),
            Path.of("window", "ImagePaths.java"),
            Path.of("window", "CardChoice.java"),
            Path.of("window", "TargetSelection.java"),
            Path.of("window", "StateChange.java"),
            Path.of("window", "MapLayout.java"),
            Path.of("window", "BattleReadout.java"),
            Path.of("BattleLogText.java"),
            Path.of("RunView.java"),
            Path.of("RunLogText.java"));

    @Test
    void sourceFolderIsFound() {
        // 시험이 엉뚱한 폴더에서 돌아 아무것도 검사하지 않는 일을 막는다.
        assertTrue(Files.isDirectory(SOURCES.resolve("window")), SOURCES.toAbsolutePath().toString());
    }

    @Test
    void logicClassesDoNotImportJavaFx() throws IOException {
        for (Path relative : LOGIC_CLASSES) {
            Path file = SOURCES.resolve(relative);
            if (!Files.exists(file)) {
                continue;
            }
            String source = Files.readString(file, StandardCharsets.UTF_8);
            assertFalse(source.contains("import javafx"), relative + "가 javafx를 가져옵니다");
        }
    }
}
