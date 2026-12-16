package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.accepted;
import static chiikawa.server.run.RunFixtures.field;
import static chiikawa.server.run.RunFixtures.win;
import static chiikawa.server.run.RunFixtures.winBattle;
import static org.junit.jupiter.api.Assertions.assertEquals;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.server.run.RunResult.Outgoing;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** 018: 개인 DECK에 받는 사람의 지금 골드 잔액이 붙는다. */
class RunDeckGoldTest {

    private static final RunMap MAP = new RunMap(List.of(
            new MapNode("1-1", NodeKind.BATTLE, MonsterKind.GOBLIN),
            new MapNode("2-1", NodeKind.SHOP, null),
            new MapNode("3-1", NodeKind.MID_BOSS, MonsterKind.DEKATSUYO),
            new MapNode("4-1", NodeKind.BATTLE, MonsterKind.GOBLIN),
            new MapNode("5-1", NodeKind.FINAL_BOSS, MonsterKind.ANOKO)), List.of(
            new MapEdge("1-1", "2-1"), new MapEdge("2-1", "3-1"),
            new MapEdge("3-1", "4-1"), new MapEdge("4-1", "5-1")));

    private static Run run(String... nicknames) {
        List<PlayerEntry> players = new ArrayList<>();
        for (String nickname : nicknames) {
            players.add(new PlayerEntry(nickname, Character.USAGI, true));
        }
        Run run = new Run(players, MAP, new Random(1));
        run.start();
        return run;
    }

    private static Message lastTo(List<Outgoing> out, String nickname, MessageType type) {
        return out.stream().filter(item -> nickname.equals(item.to()) && item.message().type() == type)
                .map(Outgoing::message).reduce((a, b) -> b).orElseThrow();
    }

    @Test
    void 전투_보상_단계의_DECK에_승리_골드가_반영된다() {
        Run run = run("가", "나");
        List<Outgoing> out = winBattle(run);
        for (String nickname : List.of("가", "나")) {
            assertEquals(String.valueOf(Shop.BATTLE_GOLD), field(lastTo(out, nickname, MessageType.DECK), Message.GOLD));
        }
    }

    @Test
    void 구매_직후_다른_사람을_기다리는_동안에도_줄어든_잔액을_보낸다() {
        Run run = run("가", "나");
        List<Outgoing> out = win(run);
        assertEquals(RunPhase.SHOP, run.phase());
        run.player("가").addGold(100);
        ChoiceOption first = ChoiceOption.decodeList(field(lastTo(out, "가", MessageType.CHOICES), Message.OPTIONS))
                .getFirst();

        out = accepted(run.choose("가", first.id()));

        assertEquals(RunPhase.SHOP, run.phase(), "나는 아직 고르는 중이다");
        Message deck = lastTo(out, "가", MessageType.DECK);
        assertEquals(String.valueOf(run.gold("가")), field(deck, Message.GOLD));
        assertEquals(Shop.BATTLE_GOLD + 100 - Shop.price(first.card()), run.gold("가"));
    }
}
