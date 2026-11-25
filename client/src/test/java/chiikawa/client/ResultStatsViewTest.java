package chiikawa.client;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResultStatsViewTest {
    static ResultStats stats() {
        return new ResultStats(List.of(new ResultStats.Row("가", true, 11, 9, 3, 4, 5, 1)), 1, 1, 1);
    }
    @Test void acceptsServerValuesWithoutCalculatingAndMalformedMessageIsAtomic() {
        var run = new RunView(); assertTrue(run.stats().isEmpty());
        run.accept(stats().toMessage()); assertEquals(stats(), run.stats().orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> run.accept(new Message(MessageType.RUN_STATS, java.util.Map.of())));
        assertEquals(stats(), run.stats().orElseThrow());
    }
    @Test void textIncludesEveryCounterLeftAndServerLeaders() {
        String table = String.join("\n", ResultStatsText.lines(stats()));
        for (String word : List.of("피해", "준 보호막", "막음", "회복", "카드", "쓰러짐", "가", "나감", "11", "9", "3", "4", "5", "1")) {
            assertTrue(table.contains(word), word);
        }
        var noLeader = new ResultStats(stats().players(), 0, 0, 0);
        assertTrue(ResultStatsText.awards(noLeader).isEmpty());
    }
}
