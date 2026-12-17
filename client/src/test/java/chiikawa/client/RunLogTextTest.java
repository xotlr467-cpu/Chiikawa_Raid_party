package chiikawa.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RunEntries.LogEvent;
import chiikawa.common.protocol.RunEntries.MapNode;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunLogTextTest {

    @Test
    void 판_기록_문장() {
        assertEquals("2-1 휴식 칸으로 갑니다", RunLogText.format(Message.runLog(LogEvent.MOVE, "2-1", "REST")));
        assertEquals("3-1 중간보스 칸으로 갑니다", RunLogText.format(Message.runLog(LogEvent.MOVE, "3-1", "MID_BOSS")));
        assertEquals("지용 HP 9 회복", RunLogText.format(Message.runLog(LogEvent.HEAL, "지용", "9")));
        assertEquals("지용 HP 6으로 다시 일어남", RunLogText.format(Message.runLog(LogEvent.REVIVE, "지용", "6")));
        assertEquals("태식 카드 얻음: 날뛰기", RunLogText.format(Message.runLog(LogEvent.GAIN, "태식", "RAMPAGE")));
        assertEquals("태식 카드 강화: 콩 +1", RunLogText.format(Message.runLog(LogEvent.UPGRADE, "태식", "KONG+")));
        assertEquals("지용 건너뜀", RunLogText.format(Message.runLog(LogEvent.SKIP, "지용", "")));
    }

    @Test
    void 칸_이름에는_몬스터를_붙인다() {
        assertEquals("일반 전투(고블린)", RunLogText.node(new MapNode("1-1", NodeKind.BATTLE, MonsterKind.GOBLIN)));
        assertEquals("최종보스(아노코)", RunLogText.node(new MapNode("5-1", NodeKind.FINAL_BOSS, MonsterKind.ANOKO)));
        assertEquals("강화", RunLogText.node(new MapNode("4-2", NodeKind.UPGRADE, null)));
    }

    @Test
    void 판_기록이_아니면_거절한다() {
        assertThrows(IllegalArgumentException.class, () -> RunLogText.format(Message.battleEnd("VICTORY")));
    }

    @Test
    void 전투_기록의_강화_카드_이름에도_더하기가_붙는다() {
        assertEquals("태식: 콩 +1 → 몬스터 피해 8", BattleLogText.format(Message.battleLog("태식", "KONG+",
                List.of(new chiikawa.common.protocol.BattleEntries.EffectEntry("@MONSTER", "DAMAGE", 8))), null));
    }
}
