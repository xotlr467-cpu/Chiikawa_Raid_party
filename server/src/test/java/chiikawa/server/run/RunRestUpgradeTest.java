package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.accepted;
import static chiikawa.server.run.RunFixtures.field;
import static chiikawa.server.run.RunFixtures.last;
import static chiikawa.server.run.RunFixtures.rejected;
import static chiikawa.server.run.RunFixtures.run;
import static chiikawa.server.run.RunFixtures.types;
import static chiikawa.server.run.RunFixtures.win;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.server.battle.Card;
import chiikawa.server.run.RunResult.Outgoing;
import java.util.List;
import org.junit.jupiter.api.Test;

/** US3: 휴식 칸과 강화 칸 (FR-021~FR-024). 지도는 RunFixtures.MAP (2-1 휴식, 4-2 강화). */
class RunRestUpgradeTest {

    private static List<Message> logs(List<Outgoing> out, String event) {
        return out.stream().map(Outgoing::message)
                .filter(message -> message.type() == MessageType.RUN_LOG && field(message, Message.EVENT).equals(event))
                .toList();
    }

    /** 1-1을 이기고 2-1 휴식 칸으로 간다. 휴식 뒤 다음 칸은 3-1 하나라 바로 중간보스 전투가 열린다. */
    private static List<Outgoing> toRest(Run run, String... nicknames) {
        run.start();
        for (String nickname : nicknames) {
            run.vote(nickname, "1-1");
        }
        return win(run);
    }

    /** 1-1 → 2-1 → 3-1을 이기고 4-2 강화 칸에 투표한다. */
    private static List<Outgoing> toUpgrade(Run run, String... nicknames) {
        toRest(run, nicknames);
        win(run);
        List<Outgoing> out = List.of();
        for (String nickname : nicknames) {
            out = accepted(run.vote(nickname, "4-2"));
        }
        return out;
    }

    private static List<ChoiceOption> upgradeChoices(List<Outgoing> out, String nickname) {
        Message choices = out.stream().filter(outgoing -> nickname.equals(outgoing.to())
                        && outgoing.message().type() == MessageType.CHOICES)
                .map(Outgoing::message).reduce((a, b) -> b).orElseThrow();
        assertEquals("UPGRADE", field(choices, Message.KIND));
        return ChoiceOption.decodeList(field(choices, Message.OPTIONS));
    }

    @Test
    void 휴식은_최대_HP의_30퍼센트를_회복하고_바로_다음_칸으로_간다() {
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-1");
        run.vote("나", "1-1");
        chiikawa.server.battle.BattleTestAccess.setPlayerHp(run.battle(), "가", 10);
        chiikawa.server.battle.BattleTestAccess.setPlayerHp(run.battle(), "나", 28);
        List<Outgoing> out = win(run);

        List<Message> heals = logs(out, "HEAL");
        assertEquals(2, heals.size());
        assertEquals("가", field(heals.get(0), Message.TARGET));
        assertEquals("9", field(heals.get(0), Message.VALUE)); // 우사기 30 × 30% = 9
        assertEquals("2", field(heals.get(1), Message.VALUE)); // 28 → 30, 최대 HP를 넘지 않음
        assertEquals(19, run.player("가").hp());
        assertEquals(30, run.player("나").hp());
        // 휴식 → 다음 칸(3-1)이 하나라 투표 없이 중간보스 전투
        assertEquals(RunPhase.BATTLE, run.phase());
        assertEquals("3-1", field(last(out, MessageType.RUN_STATE), Message.NODE));
    }

    @Test
    void 휴식_기록은_이동_기록_다음에_온다() {
        List<Outgoing> out = toRest(run("가"), "가");
        List<String> events = out.stream().map(Outgoing::message)
                .filter(message -> message.type() == MessageType.RUN_LOG)
                .map(message -> field(message, Message.EVENT) + ":" + field(message, Message.TARGET)).toList();
        assertEquals(List.of("GOLD:가", "SKIP:가", "MOVE:2-1", "HEAL:가", "MOVE:3-1"), events);
    }

    @Test
    void 끊긴_사람은_휴식으로_회복하지_않는다() {
        Run run = run("가", "나");
        run.start();
        run.vote("가", "1-1");
        run.vote("나", "1-1");
        run.leave("나");
        List<Outgoing> out = win(run);
        assertEquals(1, logs(out, "HEAL").size());
    }

    @Test
    void 강화_칸은_사람마다_강화_안_된_내_카드를_후보로_보낸다() {
        Run run = run("가", "나");
        List<Outgoing> out = toUpgrade(run, "가", "나");

        assertEquals(RunPhase.UPGRADE, run.phase());
        Message state = last(out, MessageType.RUN_STATE);
        assertEquals("UPGRADE", field(state, Message.PHASE));
        assertEquals("가,나", field(state, Message.WAITING));
        assertEquals(String.valueOf(Run.CHOICE_LIMIT_MS), field(state, Message.TIME_LEFT_MS));
        List<ChoiceOption> mine = upgradeChoices(out, "가");
        assertEquals(run.player("가").deck().stream().map(Card::id).toList(),
                mine.stream().map(ChoiceOption::id).toList());
        assertTrue(mine.stream().noneMatch(option -> option.card().upgraded()));
        assertTrue(upgradeChoices(out, "나").stream().allMatch(option -> option.id().matches("c\\d+")));
    }

    @Test
    void 고른_카드는_같은_번호로_강화되고_다음_전투에서_강화_표기로_나온다() {
        Run run = run("가");
        List<Outgoing> out = toUpgrade(run, "가");
        ChoiceOption target = upgradeChoices(out, "가").getFirst();

        out = accepted(run.choose("가", target.id()));

        Message log = logs(out, "UPGRADE").getFirst();
        assertEquals(target.card().upgrade().key(), field(log, Message.VALUE));
        Card upgraded = run.player("가").deck().stream().filter(card -> card.id().equals(target.id()))
                .findFirst().orElseThrow();
        assertEquals(new CardRef(target.card().kind(), true), upgraded.card());
        assertEquals(10, run.player("가").deck().size());
        // 강화 뒤 다음 칸(5-1)이 하나라 바로 최종보스 전투
        assertEquals(RunPhase.BATTLE, run.phase());
        String hand = field(last(out, MessageType.HAND), Message.CARDS);
        List<HandCard> cards = HandCard.decodeList(hand);
        cards.stream().filter(card -> card.id().equals(target.id()))
                .forEach(card -> assertTrue(card.upgraded()));
    }

    @Test
    void 남의_카드와_없는_카드는_고를_수_없다() {
        Run run = run("가", "나");
        List<Outgoing> out = toUpgrade(run, "가", "나");
        String othersCard = upgradeChoices(out, "나").getFirst().id();
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", othersCard)));
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", "r1")));
        assertEquals(RejectCode.NOT_IN_BATTLE, rejected(run.play("가", "c1", null)));
        assertEquals(RejectCode.NOT_IN_BATTLE, rejected(run.endTurn("가")));
    }

    @Test
    void 강화할_카드가_없으면_후보가_비고_건너뛰기만_된다() {
        Run run = run("가");
        toRest(run, "가");
        win(run);
        RunPlayer me = run.player("가");
        for (Card card : me.deck()) {
            me.replaceCard(new Card(card.id(), card.card().upgrade().upgrade()));
        }
        List<Outgoing> out = accepted(run.vote("가", "4-2"));
        assertTrue(upgradeChoices(out, "가").isEmpty());
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", "c1")));
        accepted(run.choose("가", Message.SKIP));
        assertEquals(RunPhase.BATTLE, run.phase());
    }

    @Test
    void v2는_후보에_남고_v3는_제외되며_덱에_두_번째_강화가_반영된다() {
        Run run = run("가");
        toRest(run, "가");
        win(run);
        RunPlayer me = run.player("가");
        Card prior = me.deck().getFirst();
        Card capped = me.deck().get(1);
        me.replaceCard(new Card(prior.id(), prior.card().upgrade()));
        me.replaceCard(new Card(capped.id(), capped.card().upgrade().upgrade()));

        var choices = upgradeChoices(accepted(run.vote("가", "4-2")), "가");
        assertTrue(choices.stream().anyMatch(option -> option.id().equals(prior.id()) && option.card().level() == 2));
        assertTrue(choices.stream().noneMatch(option -> option.id().equals(capped.id())));
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", capped.id())));
        var out = accepted(run.choose("가", prior.id()));
        var deck = HandCard.decodeList(field(last(out, MessageType.DECK), Message.CARDS));
        assertTrue(deck.stream().anyMatch(card -> card.id().equals(prior.id()) && card.card().level() == 3));
        assertEquals(prior.card().key() + "++", field(logs(out, "UPGRADE").getFirst(), Message.VALUE));
    }

    @Test
    void 강화_마감까지_안_고르면_건너뛴다() {
        Run run = run("가", "나");
        toUpgrade(run, "가", "나");
        run.choose("가", Message.SKIP);
        List<Outgoing> out = accepted(run.timeout(run.timerSeq()));
        assertEquals("나", field(logs(out, "SKIP").getFirst(), Message.TARGET));
        assertTrue(types(out).contains(MessageType.BATTLE_STATE));
        assertEquals(CardKind.class, run.player("나").deck().getFirst().kind().getClass());
        assertTrue(run.player("나").deck().stream().noneMatch(card -> card.card().upgraded()));
    }
}
