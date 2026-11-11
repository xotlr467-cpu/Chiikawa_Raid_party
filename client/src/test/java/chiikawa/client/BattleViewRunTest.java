package chiikawa.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 004: 판 안에서 전투가 여러 번 열린다. */
class BattleViewRunTest {

    private static Message state(int round, String result, String monster, MonsterKind kind) {
        return Message.battleState(round, result.equals("ONGOING") ? "태식" : "", 0, result,
                new MonsterEntry(monster, 10, 20, 0, 0, MonsterAction.CLUB),
                List.of(new BattlePlayerEntry("태식", Character.USAGI, 30, 30, 0, 0, 3, 5, 5, 0, "ALIVE")), kind);
    }

    @Test
    void 몬스터_종류를_보관하고_없으면_null이다() {
        BattleView view = new BattleView();
        assertNull(view.monsterKind());
        view.accept(state(1, "ONGOING", "고블린", MonsterKind.GOBLIN));
        assertEquals(MonsterKind.GOBLIN, view.monsterKind());
    }

    @Test
    void 새_전투가_열리면_지난_전투_기록을_비운다() {
        BattleView view = new BattleView();
        view.accept(state(1, "ONGOING", "고블린", MonsterKind.GOBLIN));
        view.accept(Message.battleLog("@MONSTER", "CLUB", List.of()));
        view.accept(state(2, "VICTORY", "고블린", MonsterKind.GOBLIN));
        view.accept(Message.battleEnd("VICTORY"));
        assertEquals(1, view.logs().size());

        view.accept(state(1, "ONGOING", "데카츠요", MonsterKind.DEKATSUYO));
        assertEquals(0, view.logs().size());
        assertEquals("ONGOING", view.result());
        assertEquals(MonsterKind.DEKATSUYO, view.monsterKind());
        assertEquals(1, view.round());
    }
}
