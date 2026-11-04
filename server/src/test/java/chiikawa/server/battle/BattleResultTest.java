package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.protocol.Message;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BattleResultTest {

    @Test
    void unchangedHasNothingToSend() {
        BattleResult.Accepted result = BattleResult.Accepted.unchanged();

        assertTrue(result.logs().isEmpty());
        assertTrue(result.toAll().isEmpty());
        assertTrue(result.hands().isEmpty());
    }

    @Test
    void keepsHandOrderAsGiven() {
        Map<String, Message> hands = new LinkedHashMap<>();
        for (String nickname : List.of("태식", "지용", "가", "나", "다")) {
            hands.put(nickname, Message.hand(List.of()));
        }

        BattleResult.Accepted result = new BattleResult.Accepted(List.of(), List.of(), hands);

        assertEquals(List.of("태식", "지용", "가", "나", "다"), List.copyOf(result.hands().keySet()));
    }

    @Test
    void copiesAndLocksItsContents() {
        List<Message> logs = new ArrayList<>();
        Map<String, Message> hands = new LinkedHashMap<>();

        BattleResult.Accepted result = new BattleResult.Accepted(logs, List.of(), hands);
        logs.add(Message.battleEnd("VICTORY"));
        hands.put("태식", Message.hand(List.of()));

        assertTrue(result.logs().isEmpty());
        assertTrue(result.hands().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> result.hands().put("태식", null));
    }
}
