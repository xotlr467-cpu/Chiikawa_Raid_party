package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** 몬스터 공격 대상 예고: 한 명 공격의 대상을 미리 정해 BATTLE_STATE에 싣고, 실행 때 그 사람을 친다. */
class BattleIntentTargetTest {

    private static List<Card> deck(String prefix, CardKind kind) {
        List<Card> cards = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            cards.add(new Card(prefix + i, kind));
        }
        return cards;
    }

    /** 데카츠요(주먹질 → 휘두르기 → 힘 모으기). 모두 콩만 든다. */
    private static Battle dekatsuyo(long seed, String... nicknames) {
        return start(MonsterKind.DEKATSUYO, seed, nicknames);
    }

    private static Battle start(MonsterKind kind, long seed, String... nicknames) {
        List<Seat> seats = new ArrayList<>();
        for (String nickname : nicknames) {
            seats.add(new Seat(nickname, Character.CHIIKAWA, 40, 40, deck(nickname, CardKind.KONG), true));
        }
        Battle battle = new Battle(seats, kind, new Random(seed),
                new RunStatistics(List.of(nicknames)), 0);
        assertInstanceOf(BattleResult.Accepted.class, battle.start());
        return battle;
    }

    private static Optional<String> sentTarget(Battle battle) {
        MessageCodec codec = new MessageCodec();
        return codec.decode(codec.encode(battle.snapshot(0))).field(Message.INTENT_TARGET);
    }

    private static void endRound(Battle battle, String... order) {
        for (String nickname : order) {
            assertInstanceOf(BattleResult.Accepted.class, battle.endTurn(nickname));
        }
    }

    @Test
    void 한_명_공격_예고에는_대상이_실리고_실행은_그_사람을_친다() {
        for (long seed = 0; seed < 20; seed++) {
            Battle battle = dekatsuyo(seed, "가", "나", "다");
            assertEquals(MonsterAction.PUNCH, battle.monster().intent());
            String target = battle.intentTarget().orElseThrow();
            assertEquals(Optional.of(target), sentTarget(battle));

            endRound(battle, "가", "나", "다");

            for (String nickname : List.of("가", "나", "다")) {
                int expected = nickname.equals(target) ? 32 : 40;
                assertEquals(expected, battle.player(nickname).hp(), "seed=" + seed + " " + nickname);
            }
        }
    }

    @Test
    void 대상은_라운드_안에서_바뀌지_않는다() {
        Battle battle = dekatsuyo(7, "가", "나", "다");
        String target = battle.intentTarget().orElseThrow();
        battle.endTurn("가");
        assertEquals(Optional.of(target), battle.intentTarget());
        battle.endTurn("나");
        assertEquals(Optional.of(target), sentTarget(battle));
    }

    @Test
    void 한_명_공격이_아닌_예고에는_대상이_없다() {
        Battle battle = dekatsuyo(3, "가", "나");
        endRound(battle, "가", "나");
        assertEquals(MonsterAction.SWING, battle.monster().intent());
        assertEquals(Optional.empty(), battle.intentTarget());
        assertEquals(Optional.empty(), sentTarget(battle));
    }

    @Test
    void 다음_한_명_공격_예고가_나오면_대상을_새로_정한다() {
        Battle battle = dekatsuyo(5, "가", "나");
        endRound(battle, "가", "나"); // 주먹질 → 휘두르기 예고
        endRound(battle, "가", "나"); // 휘두르기 → 힘 모으기 예고
        endRound(battle, "가", "나"); // 힘 모으기 → 주먹질 예고
        assertEquals(MonsterAction.PUNCH, battle.monster().intent());
        assertTrue(battle.intentTarget().isPresent());
    }

    @Test
    void 대상이_나가면_남은_사람_중에서_다시_정한다() {
        Battle battle = dekatsuyo(11, "가", "나");
        String target = battle.intentTarget().orElseThrow();
        String other = target.equals("가") ? "나" : "가";

        battle.leave(target);

        assertEquals(Optional.of(other), battle.intentTarget());
        assertEquals(Optional.of(other), sentTarget(battle));
    }

    @Test
    void 대상이_쓰러지면_살아_있는_사람_중에서_다시_정한다() {
        Battle battle = dekatsuyo(13, "가", "나", "다");
        String target = battle.intentTarget().orElseThrow();
        String player = battle.currentTurn().orElseThrow();
        battle.player(target).setHp(0);

        // 카드 효과 뒤 settle이 쓰러짐을 확인하고 대상을 다시 고른다.
        battle.play(player, battle.player(player).pile().hand().getFirst().id(), null);

        String next = battle.intentTarget().orElseThrow();
        assertNotEquals(target, next);
        assertTrue(battle.player(next).isAlive());
    }

    @Test
    void 대상이_아닌_사람이_나가면_대상은_그대로이다() {
        Battle battle = dekatsuyo(17, "가", "나", "다");
        String target = battle.intentTarget().orElseThrow();
        String bystander = List.of("가", "나", "다").stream().filter(name -> !name.equals(target))
                .reduce((first, second) -> second).orElseThrow();

        battle.leave(bystander);

        assertEquals(Optional.of(target), battle.intentTarget());
    }

    @Test
    void 페이즈가_바뀌면_대상을_다시_맞춘다() {
        Battle battle = start(MonsterKind.ANOKO, 1, "가", "나");
        assertEquals(MonsterAction.ROAR, battle.monster().intent());
        assertEquals(Optional.empty(), battle.intentTarget());
        endRound(battle, "가", "나");
        assertEquals(MonsterAction.SMASH, battle.monster().intent());
        assertTrue(battle.intentTarget().isPresent());

        battle.monster().setShield(0);
        battle.monster().setHp(MonsterKind.ANOKO.maxHp(2) / 2 + 1);
        battle.play("가", battle.player("가").pile().hand().getFirst().id(), null);

        assertEquals(2, battle.monster().phase());
        assertEquals(MonsterAction.ROAR, battle.monster().intent());
        assertEquals(Optional.empty(), battle.intentTarget(), "새 예고(포효)는 한 명 공격이 아니다");
        assertEquals(Optional.empty(), sentTarget(battle));
    }

    @Test
    void 끝난_전투에는_대상이_없다() {
        Battle battle = dekatsuyo(19, "가", "나");
        battle.monster().setHp(1);
        battle.play("가", battle.player("가").pile().hand().getFirst().id(), null);
        assertEquals(BattleOutcome.VICTORY, battle.outcome());
        assertEquals(Optional.empty(), battle.intentTarget());
        assertEquals(Optional.empty(), sentTarget(battle));
    }
}
