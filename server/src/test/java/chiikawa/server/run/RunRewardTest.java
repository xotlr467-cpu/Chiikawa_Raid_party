package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.accepted;
import static chiikawa.server.run.RunFixtures.field;
import static chiikawa.server.run.RunFixtures.last;
import static chiikawa.server.run.RunFixtures.rejected;
import static chiikawa.server.run.RunFixtures.run;
import static chiikawa.server.run.RunFixtures.types;
import static chiikawa.server.run.RunFixtures.win;
import static chiikawa.server.run.RunFixtures.winBattle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.server.battle.BattleTestAccess;
import chiikawa.server.battle.Card;
import chiikawa.server.run.RunResult.Outgoing;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** US2: 전투 승리 보상 (FR-016~FR-019). */
class RunRewardTest {

    private static Run inBattle(String... nicknames) {
        Run run = run(nicknames);
        run.start();
        for (String nickname : nicknames) {
            run.vote(nickname, "1-2");
        }
        return run;
    }

    private static List<ChoiceOption> choices(List<Outgoing> out, String nickname) {
        Message choices = out.stream().filter(outgoing -> nickname.equals(outgoing.to())
                        && outgoing.message().type() == MessageType.CHOICES)
                .map(Outgoing::message).reduce((a, b) -> b).orElseThrow();
        assertEquals("REWARD", field(choices, Message.KIND));
        return ChoiceOption.decodeList(field(choices, Message.OPTIONS));
    }

    @Test
    void 이기면_판_상태_다음에_사람마다_후보를_보낸다() {
        Run run = inBattle("가", "나");
        List<Outgoing> out = winBattle(run);

        assertEquals(RunPhase.REWARD, run.phase());
        List<MessageType> types = types(out);
        int end = types.indexOf(MessageType.BATTLE_END);
        // 014: 승리 골드 기록(사람마다)이 판 상태보다 먼저 온다.
        assertEquals(List.of(MessageType.RUN_LOG, MessageType.RUN_LOG, MessageType.RUN_STATE,
                        MessageType.CHOICES, MessageType.DECK, MessageType.CHOICES, MessageType.DECK),
                types.subList(end + 1, types.size()));
        assertEquals(List.of("가", "나"), out.stream().filter(item -> item.message().type() == MessageType.DECK)
                .map(Outgoing::to).toList());
        Message state = last(out, MessageType.RUN_STATE);
        assertEquals("REWARD", field(state, Message.PHASE));
        assertEquals("가,나", field(state, Message.WAITING));
        assertEquals(String.valueOf(Run.CHOICE_LIMIT_MS), field(state, Message.TIME_LEFT_MS));
        assertEquals(3, choices(out, "가").size());
        assertEquals(3, choices(out, "나").size());
        assertEquals(Run.CHOICE_LIMIT_MS, run.timerLimitMs());
    }

    @Test
    void 고르면_덱에_새_번호로_더하고_모두에게_알린다() {
        Run run = inBattle("가", "나");
        List<Outgoing> out = winBattle(run);
        ChoiceOption second = choices(out, "가").get(1);
        int before = run.player("가").deck().size();

        out = accepted(run.choose("가", "r2"));

        assertEquals(List.of(MessageType.RUN_LOG, MessageType.DECK, MessageType.RUN_STATE), types(out));
        Message log = out.get(0).message();
        assertEquals("GAIN", field(log, Message.EVENT));
        assertEquals("가", field(log, Message.TARGET));
        assertEquals(second.card().key(), field(log, Message.VALUE));
        assertEquals("가", out.get(1).to());
        assertEquals("나", field(out.get(2).message(), Message.WAITING));
        List<Card> deck = run.player("가").deck();
        assertEquals(before + 1, deck.size());
        Card added = deck.getLast();
        assertEquals(second.card(), added.card());
        Set<String> ids = new HashSet<>();
        run.player("가").deck().forEach(card -> ids.add(card.id()));
        run.player("나").deck().forEach(card -> ids.add(card.id()));
        assertEquals(21, ids.size(), "카드 번호는 판 안에서 겹치지 않는다");
        assertEquals("c21", added.id());
        var sentDeck = chiikawa.common.protocol.BattleEntries.HandCard.decodeList(field(out.get(1).message(), Message.CARDS));
        assertEquals(second.card(), sentDeck.getLast().card());
    }

    @Test
    void 모두_고르면_다음_칸으로_가고_새_카드가_다음_전투_덱에_들어간다() {
        Run run = inBattle("가");
        winBattle(run);
        List<Outgoing> out = accepted(run.choose("가", "r1"));

        assertEquals(RunPhase.VOTE, run.phase());
        assertEquals("2-1,2-2", field(last(out, MessageType.RUN_STATE), Message.OPTIONS));
        out = accepted(run.vote("가", "2-2"));
        String players = field(last(out, MessageType.BATTLE_STATE), Message.PLAYERS);
        // 손패 5장 + 덱 6장 = 11장
        String[] me = players.split(":");
        assertEquals(11, Integer.parseInt(me[7]) + Integer.parseInt(me[8]));
    }

    @Test
    void 건너뛰면_덱은_그대로이다() {
        Run run = inBattle("가");
        winBattle(run);
        List<Outgoing> out = accepted(run.choose("가", Message.SKIP));
        assertEquals("SKIP", field(out.getFirst().message(), Message.EVENT));
        assertEquals("", field(out.getFirst().message(), Message.VALUE));
        assertEquals(10, run.player("가").deck().size());
    }

    @Test
    void 마감까지_안_고른_사람은_건너뛴다() {
        Run run = inBattle("가", "나");
        winBattle(run);
        run.choose("가", "r1");
        List<Outgoing> out = accepted(run.timeout(run.timerSeq()));

        assertEquals(Message.runLog(chiikawa.common.protocol.RunEntries.LogEvent.SKIP, "나", ""),
                out.getFirst().message());
        assertEquals(RunPhase.VOTE, run.phase());
        assertEquals(10, run.player("나").deck().size());
    }

    @Test
    void 고를_때가_아니거나_이미_골랐거나_없는_후보면_거절한다() {
        Run run = inBattle("가", "나");
        assertEquals(RejectCode.NOT_CHOOSING, rejected(run.choose("가", "r1")));
        winBattle(run);
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", "r4")));
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", "c1")));
        assertEquals(RejectCode.NOT_IN_BATTLE, rejected(run.play("가", "c1", null)));
        assertEquals(RejectCode.NOT_IN_BATTLE, rejected(run.endTurn("가")));
        assertEquals(RejectCode.NOT_VOTING, rejected(run.vote("가", "2-1")));
        run.choose("가", "r1");
        assertEquals(RejectCode.ALREADY_CHOSEN, rejected(run.choose("가", "r2")));
        assertEquals(RejectCode.ALREADY_CHOSEN, rejected(run.choose("가", Message.SKIP)));
    }

    @Test
    void 쓰러진_사람은_최대_HP_20퍼센트로_살아나고_보상도_받는다() {
        Run run = inBattle("가", "나");
        BattleTestAccess.setPlayerHp(run.battle(), "나", 0);
        run.battle().endTurn("가"); // 차례를 넘겨 나가 쓰러진 것을 전투가 확인하게 한다
        List<Outgoing> out = RunFixtures.winBattle(run);

        Message revive = out.stream().map(Outgoing::message)
                .filter(message -> message.type() == MessageType.RUN_LOG).findFirst().orElseThrow();
        assertEquals("REVIVE", field(revive, Message.EVENT));
        assertEquals("나", field(revive, Message.TARGET));
        assertEquals("6", field(revive, Message.VALUE)); // 우사기 30 × 20%
        assertEquals(6, run.player("나").hp());
        assertTrue(types(out).indexOf(MessageType.RUN_LOG) < types(out).lastIndexOf(MessageType.RUN_STATE));
        assertEquals(3, choices(out, "나").size());
    }

    @Test
    void 끊긴_사람은_살아나지_않고_보상도_받지_않는다() {
        Run run = inBattle("가", "나");
        run.leave("나");
        List<Outgoing> out = winBattle(run);
        assertTrue(out.stream().noneMatch(outgoing -> "나".equals(outgoing.to())));
        assertEquals("가", field(last(out, MessageType.RUN_STATE), Message.WAITING));
        // 014: 끊긴 사람은 골드도 받지 않는다. 기록은 남은 사람의 골드뿐이다.
        assertEquals(List.of("GOLD:가"), out.stream().map(Outgoing::message)
                .filter(message -> message.type() == MessageType.RUN_LOG)
                .map(message -> field(message, Message.EVENT) + ":" + field(message, Message.TARGET)).toList());
        assertEquals(0, run.gold("나"));
    }

    @Test
    void 보상_중_끊기면_남은_사람이_다_골랐을_때_바로_넘어간다() {
        Run run = inBattle("가", "나");
        winBattle(run);
        run.choose("가", "r1");
        List<Outgoing> out = accepted(run.leave("나"));
        assertEquals(RunPhase.VOTE, run.phase());
        assertEquals("VOTE", field(last(out, MessageType.RUN_STATE), Message.PHASE));
    }

    @Test
    void 중간보스_보상에는_강화된_카드가_한_장_있다() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-1");
        win(run); // 1-1 → 2-1(휴식, 지나감) → 3-1 중간보스
        List<Outgoing> out = winBattle(run);
        assertEquals(1, choices(out, "가").stream().filter(option -> option.card().upgraded()).count());
    }

    @Test
    void 최종보스를_이기면_보상_없이_끝난다() {
        Run run = run("가");
        run.start();
        run.vote("가", "1-1");
        win(run);
        win(run);
        run.vote("가", "4-1");
        win(run);
        List<Outgoing> out = winBattle(run);
        assertEquals(RunPhase.VICTORY, run.phase());
        assertFalse(types(out).contains(MessageType.CHOICES));
    }
}
