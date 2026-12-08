package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.accepted;
import static chiikawa.server.run.RunFixtures.field;
import static chiikawa.server.run.RunFixtures.last;
import static chiikawa.server.run.RunFixtures.rejected;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.Character;
import chiikawa.common.model.ForestOffer;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.server.battle.BattleTestAccess;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RunForestEventTest {
    private static final String HERBS = ForestOffer.HERBS.name();
    private static final String UPGRADE = ForestOffer.UPGRADE.name();

    private static Run arriving(int hp, String... names) {
        var map = RunFixtures.MAP;
        var nodes = map.nodes().stream().map(node -> node.id().equals("2-1")
                ? new MapNode(node.id(), NodeKind.EVENT, null) : node).toList();
        var players = java.util.Arrays.stream(names)
                .map(name -> new PlayerEntry(name, Character.USAGI, true)).toList();
        var run = new Run(players, new RunMap(nodes, map.edges()), new Random(1));
        accepted(run.start());
        for (String name : names) accepted(run.vote(name, "1-1"));
        for (String name : names) BattleTestAccess.setPlayerHp(run.battle(), name, hp);
        RunFixtures.win(run); // 이 경로에서는 보상 뒤 상인 칸으로 바로 들어간다.
        assertEquals(RunPhase.EVENT, run.phase());
        return run;
    }

    @Test
    void votesRoundTripAndLeaderWinsATie() {
        var run = arriving(15, "가", "나");
        accepted(run.vote("가", UPGRADE));
        var codec = new MessageCodec();
        var state = codec.decode(codec.encode(run.snapshot(1000)));
        assertEquals(List.of(new RunEntries.Vote("가", UPGRADE)),
                RunEntries.Vote.decodeList(field(state, Message.VOTES)));
        var result = accepted(run.vote("나", HERBS));
        assertEquals(RunPhase.UPGRADE, run.phase());
        assertEquals(12, run.player("가").hp());
        assertEquals(12, run.player("나").hp());
        assertEquals(List.of("가", "나"), result.stream().filter(item -> item.message().type() == MessageType.DECK)
                .map(RunResult.Outgoing::to).toList());
        assertEquals(RejectCode.NOT_VOTING, rejected(run.vote("가", UPGRADE)));

        String card = run.player("가").deck().getFirst().id();
        var ownDeck = last(accepted(run.choose("가", card)), MessageType.DECK);
        var cards = HandCard.decodeList(field(ownDeck, Message.CARDS));
        assertTrue(cards.stream().anyMatch(item -> item.id().equals(card) && item.card().upgraded()));
        assertTrue(run.player("나").deck().stream().noneMatch(item -> item.card().upgraded()));
    }

    @Test
    void cannotPayLethalCostAndTimeoutChoosesHerbs() {
        var run = arriving(3, "가");
        assertEquals(HERBS, field(run.snapshot(0), Message.OPTIONS));
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.vote("가", UPGRADE)));
        long timer = run.timerSeq();
        assertTrue(accepted(run.timeout(timer - 1)).isEmpty());
        var after = accepted(run.timeout(timer));
        assertEquals(RunPhase.BATTLE, run.phase());
        assertEquals(7, run.player("가").hp());
        assertEquals(HERBS, field(after.stream().map(RunResult.Outgoing::message)
                .filter(message -> message.type() == MessageType.RUN_LOG
                        && "EVENT_RESULT".equals(field(message, Message.EVENT))).findFirst().orElseThrow(), Message.VALUE));
        assertTrue(accepted(run.timeout(timer)).isEmpty());
    }

    @Test
    void changedVotesAndDepartedPlayersDoNotChargeHp() {
        var run = arriving(28, "가", "나", "다");
        accepted(run.vote("가", UPGRADE));
        accepted(run.vote("나", UPGRADE));
        accepted(run.vote("가", HERBS));
        accepted(run.leave("나"));
        accepted(run.vote("다", HERBS));
        assertEquals(30, run.player("가").hp());
        assertEquals(28, run.player("나").hp());
        assertEquals(30, run.player("다").hp());
    }
}
