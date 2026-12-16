package chiikawa.common.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.RunEntries.ChoiceKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.LogEvent;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.common.protocol.RunEntries.Vote;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunMessageTest {

    private final MessageCodec codec = new MessageCodec();

    @Test
    void 요청_두_가지() {
        assertEquals("VOTE node=2-1", codec.encode(Message.vote("2-1")));
        assertEquals("CHOOSE option=r2", codec.encode(Message.choose("r2")));
        assertEquals("CHOOSE option=SKIP", codec.encode(Message.choose(Message.SKIP)));
        assertTrue(MessageType.VOTE.isFromClient());
        assertTrue(MessageType.CHOOSE.isFromClient());
        assertFalse(MessageType.RUN_STATE.isFromClient());
    }

    @Test
    void 지도_메시지는_규약_예시와_같다() {
        String line = "RUN_MAP nodes=1-1:BATTLE:GOBLIN,1-2:BATTLE:CHIMERA,1-3:BATTLE:GOBLIN,2-1:REST:-,2-2:BATTLE:CHIMERA,"
                + "3-1:MID_BOSS:DEKATSUYO,4-1:BATTLE:GOBLIN,4-2:UPGRADE:-,5-1:FINAL_BOSS:ANOKO"
                + "|edges=1-1:2-1,1-2:2-1,1-2:2-2,1-3:2-2,2-1:3-1,2-2:3-1,3-1:4-1,3-1:4-2,4-1:5-1,4-2:5-1";
        Message message = codec.decode(line);
        assertEquals(MessageType.RUN_MAP, message.type());
        assertEquals(9, MapNode.decodeList(message.field(Message.NODES).orElseThrow()).size());
        assertEquals(line, codec.encode(Message.runMap(
                MapNode.decodeList(message.field(Message.NODES).orElseThrow()),
                MapEdge.decodeList(message.field(Message.EDGES).orElseThrow()))));
    }

    @Test
    void 가장_큰_10층_지도도_한_줄_안에_들어간다() {
        // 1~4·6~9층 3칸(가장 긴 이름), 5층 중간보스, 10층 최종보스.
        // 혼합 층 사이는 엇갈리지 않는 가장 많은 길(5개), 보스 층은 앞뒤 전부와 잇는다.
        List<MapNode> nodes = new ArrayList<>();
        for (int floor = 1; floor <= RunEntries.MAX_FLOOR; floor++) {
            if (floor == 5) {
                nodes.add(new MapNode("5-1", NodeKind.MID_BOSS, MonsterKind.DEKATSUYO));
            } else if (floor == 10) {
                nodes.add(new MapNode("10-1", NodeKind.FINAL_BOSS, MonsterKind.ANOKO));
            } else {
                for (int i = 1; i <= 3; i++) {
                    nodes.add(new MapNode(floor + "-" + i, NodeKind.BATTLE, MonsterKind.CHIMERA));
                }
            }
        }
        List<MapEdge> edges = new ArrayList<>();
        for (int floor = 1; floor < RunEntries.MAX_FLOOR; floor++) {
            int lower = floor == 5 ? 1 : 3;
            int upper = floor + 1 == 5 || floor + 1 == 10 ? 1 : 3;
            if (lower == 3 && upper == 3) {
                int[][] stairs = {{1, 1}, {1, 2}, {2, 2}, {2, 3}, {3, 3}};
                for (int[] s : stairs) {
                    edges.add(new MapEdge(floor + "-" + s[0], (floor + 1) + "-" + s[1]));
                }
            } else {
                for (int i = 1; i <= lower; i++) {
                    for (int j = 1; j <= upper; j++) {
                        edges.add(new MapEdge(floor + "-" + i, (floor + 1) + "-" + j));
                    }
                }
            }
        }
        String line = codec.encode(Message.runMap(nodes, edges));
        assertTrue(line.getBytes(StandardCharsets.UTF_8).length <= Protocol.MAX_LINE_BYTES, line.length() + "");
        Message decoded = codec.decode(line);
        assertEquals(nodes, MapNode.decodeList(decoded.field(Message.NODES).orElseThrow()));
        assertEquals(edges, MapEdge.decodeList(decoded.field(Message.EDGES).orElseThrow()));
        assertEquals(10, nodes.getLast().floor());
    }

    @Test
    void 판_상태에_10층과_10층_경로를_쓴다() {
        List<String> path = List.of("1-1", "2-1", "3-1", "4-1", "5-1", "6-1", "7-1", "8-1", "9-1", "10-1");
        Message state = Message.runState(RunPhase.VICTORY, 10, "10-1", path, List.of(), List.of(), List.of(), 0, 30);
        String line = codec.encode(state);
        assertTrue(line.contains("|floor=10|node=10-1|path=1-1,2-1,3-1,4-1,5-1,6-1,7-1,8-1,9-1,10-1|"), line);
        assertEquals(state, codec.decode(line));
        assertEquals("VOTE node=10-1", codec.encode(Message.vote("10-1")));
        assertEquals(new Vote("태식", "10-1"), Vote.decode("태식:10-1"));
    }

    @Test
    void 가장_큰_지도도_한_줄_안에_들어간다() {
        List<MapNode> nodes = new ArrayList<>();
        for (int floor = 1; floor <= 5; floor++) {
            int count = floor == 3 || floor == 5 ? 1 : 3;
            for (int i = 1; i <= count; i++) {
                NodeKind kind = floor == 3 ? NodeKind.MID_BOSS : floor == 5 ? NodeKind.FINAL_BOSS : NodeKind.BATTLE;
                MonsterKind monster = floor == 3 ? MonsterKind.DEKATSUYO
                        : floor == 5 ? MonsterKind.ANOKO : MonsterKind.CHIMERA;
                nodes.add(new MapNode(floor + "-" + i, kind, monster));
            }
        }
        List<MapEdge> edges = new ArrayList<>();
        for (MapNode from : nodes) {
            for (MapNode to : nodes) {
                if (to.floor() == from.floor() + 1) {
                    edges.add(new MapEdge(from.id(), to.id()));
                }
            }
        }
        String line = codec.encode(Message.runMap(nodes, edges));
        assertTrue(line.getBytes(StandardCharsets.UTF_8).length <= Protocol.MAX_LINE_BYTES);
    }

    @Test
    void 판_상태는_규약_순서대로_쓴다() {
        Message state = Message.runState(RunPhase.VOTE, 1, "1-2", List.of("1-2"), List.of("2-1", "2-2"),
                List.of(new Vote("태식", "2-1")), List.of(), 17350, 4);
        String line = "RUN_STATE phase=VOTE|floor=1|node=1-2|path=1-2|options=2-1,2-2|votes=태식:2-1|waiting="
                + "|timeLeftMs=17350|totalRounds=4";
        assertEquals(line, codec.encode(state));
        assertEquals(state, codec.decode(line));
        assertEquals("RUN_STATE phase=VOTE|floor=0|node=START|path=|options=1-1,1-2|votes=|waiting="
                + "|timeLeftMs=20000|totalRounds=0", codec.encode(Message.runState(RunPhase.VOTE, 0, Message.START,
                List.of(), List.of("1-1", "1-2"), List.of(), List.of(), 20000, 0)));
    }

    @Test
    void 선택지와_판_기록() {
        Message choices = Message.choices(ChoiceKind.REWARD, List.of(
                new ChoiceOption("r1", CardRef.of(CardKind.KONG)),
                new ChoiceOption("r2", new CardRef(CardKind.TEARY_PUNCH, true)),
                new ChoiceOption("r3", CardRef.of(CardKind.CHEER))));
        assertEquals("CHOICES kind=REWARD|options=r1:KONG,r2:TEARY_PUNCH+,r3:CHEER", codec.encode(choices));
        assertEquals(choices, codec.decode(codec.encode(choices)));
        assertEquals("CHOICES kind=UPGRADE|options=", codec.encode(Message.choices(ChoiceKind.UPGRADE, List.of())));

        assertEquals("RUN_LOG event=MOVE|target=2-1|value=REST",
                codec.encode(Message.runLog(LogEvent.MOVE, "2-1", "REST")));
        assertEquals("RUN_LOG event=HEAL|target=지용|value=9", codec.encode(Message.runLog(LogEvent.HEAL, "지용", "9")));
        Message skip = Message.runLog(LogEvent.SKIP, "지용", "");
        assertEquals("RUN_LOG event=SKIP|target=지용|value=", codec.encode(skip));
        assertEquals(skip, codec.decode(codec.encode(skip)));
    }

    @Test
    void 전투_상태_끝에_몬스터_종류가_붙는다() {
        Message state = Message.battleState(1, "태식", 60000, "ONGOING",
                new MonsterEntry("키메라", 38, 38, 0, 0, MonsterAction.POUNCE),
                List.of(new BattlePlayerEntry("태식", Character.USAGI, 30, 30, 0, 0, 3, 5, 5, 0, "ALIVE")),
                MonsterKind.CHIMERA);
        String line = codec.encode(state);
        assertTrue(line.endsWith("|monsterKind=CHIMERA"), line);
        assertEquals(state, codec.decode(line));
    }

    @Test
    void 손패에_강화_카드가_올_수_있다() {
        Message hand = Message.hand(List.of(new HandCard("c3", CardKind.KONG, true), new HandCard("c5", CardKind.GUARD)));
        assertEquals("HAND cards=c3:KONG+,c5:GUARD", codec.encode(hand));
        HandCard first = HandCard.decodeList("c3:KONG+,c5:GUARD").getFirst();
        assertEquals(new CardRef(CardKind.KONG, true), first.card());
        assertTrue(first.upgraded());
    }

    @Test
    void 모르는_항목은_버린다() {
        assertEquals(Message.vote("1-1"), codec.decode("VOTE node=1-1|extra=1"));
    }
}
