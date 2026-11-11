package chiikawa.client;

import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.Message;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 콘솔과 그래픽 창이 함께 쓰는 기록 문장의 계약을 확인한다. */
class BattleLogTextTest {
    private static Message log(String actor, String action, String effects) {
        return Message.battleLog(actor, action, EffectEntry.decodeList(effects));
    }

    @Test void contractExamplesAreIdenticalForConsoleAndWindow() {
        assertEquals("태식: 연타 → 큰괴물 피해 3, 3", BattleLogText.format(
                log("태식", "COMBO", "@MONSTER:DAMAGE:3,@MONSTER:DAMAGE:3"), "큰괴물"));
        assertEquals("큰괴물: 주먹질 → 지용 보호막 흡수 6, 지용 피해 2", BattleLogText.format(
                log("@MONSTER", "PUNCH", "지용:BLOCKED:6,지용:DAMAGE:2"), "큰괴물"));
        assertEquals("지용: 시간 초과", BattleLogText.format(log("지용", "TIMEOUT", ""), "큰괴물"));
    }

    @Test void downLeftAndEmptyEffectsDoNotLeaveAnEmptyArrow() {
        assertEquals("지용: 쓰러짐", BattleLogText.format(log("지용", "DOWN", ""), "큰괴물"));
        assertEquals("지용: 연결 끊김(쓰러짐)", BattleLogText.format(log("지용", "LEFT", ""), "큰괴물"));
        assertEquals("지용: 호호", BattleLogText.format(log("지용", "CHEER", ""), "큰괴물"));
        // 실제로 회복한 양 0은 버리지 않는다.
        assertEquals("지용: 호호 → 태식 회복 0", BattleLogText.format(log("지용", "CHEER", "태식:HEAL:0"), "큰괴물"));
    }

    @Test void missingMonsterSnapshotUsesFallbackForActorAndTarget() {
        assertEquals("몬스터: 주먹질 → 태식 피해 8", BattleLogText.format(log("@MONSTER", "PUNCH", "태식:DAMAGE:8"), null));
        assertEquals("태식: 치기 → 몬스터 피해 6", BattleLogText.format(log("태식", "HIT", "@MONSTER:DAMAGE:6"), null));
    }

    @Test void adjacentRepeatedEffectsKeepActualNumbersAndOrder() {
        Message message = log("태식", "COMBO", "@MONSTER:DAMAGE:3,@MONSTER:DAMAGE:2,@MONSTER:BLOCKED:1,@MONSTER:DAMAGE:1");
        assertEquals("태식: 연타 → 큰괴물 피해 3, 2, 큰괴물 보호막 흡수 1, 큰괴물 피해 1",
                BattleLogText.format(message, "큰괴물"));
        assertEquals("@MONSTER:DAMAGE:3,@MONSTER:DAMAGE:2,@MONSTER:BLOCKED:1,@MONSTER:DAMAGE:1",
                message.field(Message.EFFECTS).orElseThrow());
        assertEquals(BattleLogText.format(message, "큰괴물"), BattleLogText.format(message, "큰괴물"));
    }

    @Test void healingShieldBuffAndEnergyUseServerValues() {
        assertEquals("큰괴물: 힘 모으기 → 큰괴물 보호막 10, 큰괴물 강화 3", BattleLogText.format(
                log("@MONSTER", "CHARGE", "@MONSTER:SHIELD:10,@MONSTER:BUFF:3"), "큰괴물"));
        assertEquals("태식: 우라! → 태식 기력 1, 태식 HP 감소 2", BattleLogText.format(
                log("태식", "URA", "태식:ENERGY:1,태식:LOSE_HP:2"), "큰괴물"));
        assertEquals("태식: 반반 → 큰괴물 피해 7, 태식 보호막 5", BattleLogText.format(
                log("태식", "HALF_HALF", "@MONSTER:DAMAGE:7,태식:SHIELD:5"), "큰괴물"));
    }

    @Test void futureActionAndEffectNamesRemainVisibleAndNonLogInputIsRejected() {
        assertEquals("태식: FUTURE → 지용 FUTURE_EFFECT 2", BattleLogText.format(
                log("태식", "FUTURE", "지용:FUTURE_EFFECT:2"), "큰괴물"));
        assertThrows(IllegalArgumentException.class, () -> BattleLogText.format(Message.hand(List.of()), "큰괴물"));
    }
}
