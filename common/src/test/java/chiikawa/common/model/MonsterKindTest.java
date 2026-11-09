package chiikawa.common.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MonsterKindTest {

    @Test
    void 몬스터_4종의_이름_단계_HP_행동이_표와_같다() {
        check(MonsterKind.BUG, "기치기치벌레", MonsterKind.Tier.NORMAL, List.of(20, 32, 44),
                List.of(MonsterAction.BITE, MonsterAction.BITE, MonsterAction.SCREECH));
        check(MonsterKind.ANTLION, "개미지옥", MonsterKind.Tier.NORMAL, List.of(24, 38, 52),
                List.of(MonsterAction.DRAG, MonsterAction.BURROW, MonsterAction.DRAG));
        check(MonsterKind.GREEN_BIG, "초록큰녀석", MonsterKind.Tier.MID_BOSS, List.of(50, 85, 120),
                List.of(MonsterAction.CLAW, MonsterAction.SWEEP, MonsterAction.HUNKER));
        check(MonsterKind.ANOKO, "아노코", MonsterKind.Tier.FINAL_BOSS, List.of(90, 150, 210),
                List.of(MonsterAction.ROAR, MonsterAction.SMASH, MonsterAction.QUAKE, MonsterAction.SMASH));
        assertEquals(4, MonsterKind.values().length);
        assertEquals(List.of(MonsterKind.BUG, MonsterKind.ANTLION), MonsterKind.normals());
    }

    @Test
    void 이름에는_메시지_구분_기호와_공백이_없다() {
        for (MonsterKind kind : MonsterKind.values()) {
            assertTrue(kind.displayName().matches("[^\\s:,|=]+"), kind.name());
        }
    }

    @Test
    void 인원이_1에서_3이_아니면_HP를_줄_수_없다() {
        assertThrows(IllegalArgumentException.class, () -> MonsterKind.BUG.maxHp(0));
        assertThrows(IllegalArgumentException.class, () -> MonsterKind.BUG.maxHp(4));
    }

    @Test
    void 같은_인원이면_뒤로_갈수록_HP와_가장_센_공격이_크다() {
        for (int players = 1; players <= 3; players++) {
            int normalHp = 0;
            int normalHit = 0;
            for (MonsterKind kind : MonsterKind.normals()) {
                normalHp = Math.max(normalHp, kind.maxHp(players));
                normalHit = Math.max(normalHit, kind.strongestHit());
            }
            assertTrue(normalHp < MonsterKind.GREEN_BIG.maxHp(players));
            assertTrue(MonsterKind.GREEN_BIG.maxHp(players) < MonsterKind.ANOKO.maxHp(players));
            assertTrue(normalHit < MonsterKind.GREEN_BIG.strongestHit());
            assertTrue(MonsterKind.GREEN_BIG.strongestHit() < MonsterKind.ANOKO.strongestHit());
        }
        assertEquals(7, MonsterKind.ANTLION.strongestHit());
        assertEquals(8, MonsterKind.GREEN_BIG.strongestHit());
        assertEquals(14, MonsterKind.ANOKO.strongestHit());
    }

    @Test
    void 최종보스는_다른_몬스터에게_없는_행동을_가진다() {
        Set<MonsterAction> others = new HashSet<>();
        for (MonsterKind kind : MonsterKind.values()) {
            if (kind != MonsterKind.ANOKO) {
                others.addAll(kind.pattern());
            }
        }
        assertTrue(MonsterKind.ANOKO.pattern().stream().anyMatch(action -> !others.contains(action)));
    }

    @Test
    void 행동_10종의_효과와_설명() {
        action(MonsterAction.BITE, "물기", 6, 0, 0, 0, "한 명에게 피해 6");
        action(MonsterAction.SCREECH, "기치기치", 0, 0, 0, 3, "다음 공격 +3");
        action(MonsterAction.DRAG, "끌어당기기", 7, 0, 0, 0, "한 명에게 피해 7");
        action(MonsterAction.BURROW, "숨기", 0, 0, 8, 0, "보호막 8");
        action(MonsterAction.CLAW, "할퀴기", 8, 0, 0, 0, "한 명에게 피해 8");
        action(MonsterAction.SWEEP, "휩쓸기", 0, 5, 0, 0, "모두에게 피해 5");
        action(MonsterAction.HUNKER, "웅크리기", 0, 0, 10, 3, "보호막 10, 다음 공격 +3");
        action(MonsterAction.ROAR, "포효", 0, 0, 15, 4, "보호막 15, 다음 공격 +4");
        action(MonsterAction.SMASH, "내려치기", 14, 0, 0, 0, "한 명에게 피해 14");
        action(MonsterAction.QUAKE, "땅울림", 0, 8, 0, 0, "모두에게 피해 8");
        assertEquals(10, MonsterAction.values().length);
    }

    @Test
    void 모든_행동은_어떤_몬스터든_쓴다() {
        Set<MonsterAction> used = new HashSet<>();
        Arrays.stream(MonsterKind.values()).forEach(kind -> used.addAll(kind.pattern()));
        assertEquals(Set.of(MonsterAction.values()), used);
    }

    private static void check(MonsterKind kind, String name, MonsterKind.Tier tier, List<Integer> hp,
            List<MonsterAction> pattern) {
        assertEquals(name, kind.displayName());
        assertEquals(tier, kind.tier());
        assertEquals(hp, List.of(kind.maxHp(1), kind.maxHp(2), kind.maxHp(3)));
        assertEquals(pattern, kind.pattern());
        assertThrows(UnsupportedOperationException.class, () -> kind.pattern().clear());
    }

    private static void action(MonsterAction action, String name, int damageOne, int damageAll, int shield,
            int buff, String description) {
        assertEquals(name, action.displayName());
        assertEquals(damageOne, action.damageOne());
        assertEquals(damageAll, action.damageAll());
        assertEquals(shield, action.shield());
        assertEquals(buff, action.buff());
        assertEquals(description, action.description());
        assertFalse(action.description().isBlank());
    }
}
