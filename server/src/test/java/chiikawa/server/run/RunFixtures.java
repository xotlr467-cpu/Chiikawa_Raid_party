package chiikawa.server.run;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.TeamOffer;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.server.battle.Battle;
import chiikawa.server.battle.BattleTestAccess;
import chiikawa.server.run.RunResult.Outgoing;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Run 시험에서 함께 쓰는 지도와 도우미. */
final class RunFixtures {

    private RunFixtures() {
    }

    /**
     * 정해 둔 지도.
     * <pre>
     * 1-1 전투(벌레) ─ 2-1 휴식 ─┐               ┌ 4-1 전투(벌레) ┐
     * 1-2 전투(개미) ┬ 2-1       ├ 3-1 중간보스 ┤                ├ 5-1 최종보스
     *                └ 2-2 전투(벌레) ┘           └ 4-2 강화 ──────┘
     * </pre>
     */
    static final RunMap MAP = new RunMap(List.of(
            new MapNode("1-1", NodeKind.BATTLE, MonsterKind.GOBLIN),
            new MapNode("1-2", NodeKind.BATTLE, MonsterKind.CHIMERA),
            new MapNode("2-1", NodeKind.REST, null),
            new MapNode("2-2", NodeKind.BATTLE, MonsterKind.GOBLIN),
            new MapNode("3-1", NodeKind.MID_BOSS, MonsterKind.DEKATSUYO),
            new MapNode("4-1", NodeKind.BATTLE, MonsterKind.GOBLIN),
            new MapNode("4-2", NodeKind.UPGRADE, null),
            new MapNode("5-1", NodeKind.FINAL_BOSS, MonsterKind.ANOKO)), List.of(
            new MapEdge("1-1", "2-1"), new MapEdge("1-2", "2-1"), new MapEdge("1-2", "2-2"),
            new MapEdge("2-1", "3-1"), new MapEdge("2-2", "3-1"),
            new MapEdge("3-1", "4-1"), new MapEdge("3-1", "4-2"),
            new MapEdge("4-1", "5-1"), new MapEdge("4-2", "5-1")));

    /** 모두 우사기(손패에 공격 카드가 꼭 있다). */
    static Run run(String... nicknames) {
        List<PlayerEntry> players = new ArrayList<>();
        for (String nickname : nicknames) {
            players.add(new PlayerEntry(nickname, Character.USAGI, true));
        }
        return new Run(players, MAP, new Random(1));
    }

    static List<Outgoing> accepted(RunResult result) {
        return assertInstanceOf(RunResult.Accepted.class, result).messages();
    }

    static RejectCode rejected(RunResult result) {
        return assertInstanceOf(RunResult.Rejected.class, result).code();
    }

    static List<MessageType> types(List<Outgoing> messages) {
        return messages.stream().map(outgoing -> outgoing.message().type()).toList();
    }

    static Message last(List<Outgoing> messages, MessageType type) {
        return messages.stream().map(Outgoing::message).filter(message -> message.type() == type)
                .reduce((first, second) -> second).orElseThrow();
    }

    static String field(Message message, String key) {
        return message.field(key).orElseThrow();
    }

    static String node(Run run) {
        return field(run.snapshot(0), Message.NODE);
    }

    /** 지금 차례인 사람이 몬스터 HP를 1로 만든 뒤 공격해 이긴다. 보상 단계에서 멈춘다. */
    static List<Outgoing> winBattle(Run run) {
        Battle battle = run.battle();
        String turn = battle.currentTurn().orElseThrow();
        BattleTestAccess.setMonsterHp(battle, 1);
        return accepted(run.play(turn, BattleTestAccess.attackCard(battle, turn), null));
    }

    /** 이기고, 보상이 열리면 모두 건너뛴다. 이어서 보낸 메시지를 모두 돌려준다. */
    static List<Outgoing> win(Run run) {
        boolean midBoss = run.battle().monsterKind() == MonsterKind.DEKATSUYO;
        List<Outgoing> out = new ArrayList<>(winBattle(run));
        if (run.phase() == chiikawa.common.model.RunPhase.REWARD) {
            for (String nickname : RunEntries.decodeIds(field(run.snapshot(0), Message.WAITING))) {
                out.addAll(accepted(run.choose(nickname, Message.SKIP)));
            }
        }
        if (midBoss && run.phase() == chiikawa.common.model.RunPhase.EVENT) {
            // 유물 후보는 무작위다. 기존 시험의 흐름을 지키려고 예전 두 후보로 고정하고 기본값(나무 방패)을 받는다.
            run.offerRelicsForTest(TeamOffer.RELIC_SHIELD, TeamOffer.RELIC_REST);
            out.addAll(accepted(run.timeout(run.timerSeq())));
        }
        return out;
    }
}
