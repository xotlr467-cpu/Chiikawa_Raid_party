package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.accepted;
import static chiikawa.server.run.RunFixtures.field;
import static chiikawa.server.run.RunFixtures.last;
import static chiikawa.server.run.RunFixtures.win;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RunEntries;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.server.run.RunResult.Outgoing;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** SC-002: 지도 여러 개가 모두 10층 지도 규칙을 지킨다. */
class RunMapTest {

    private static final List<Integer> MIXED_FLOORS = List.of(2, 3, 4, 6, 7, 8, 9);

    @Test
    void 지도_300개가_모두_규칙을_지킨다() {
        for (int seed = 0; seed < 300; seed++) {
            check(RunMap.generate(new Random(seed)), seed);
        }
    }

    @Test
    void 층_상수는_10층_구성이다() {
        assertEquals(10, RunMap.FLOORS);
        assertEquals(5, RunMap.MID_BOSS_FLOOR);
        assertEquals(10, RunMap.FINAL_FLOOR);
        assertEquals(RunEntries.MAX_FLOOR, RunMap.FINAL_FLOOR);
    }

    @Test
    void 같은_시드면_같은_지도이고_한_줄에_들어간다() {
        assertEquals(RunMap.generate(new Random(7)), RunMap.generate(new Random(7)));
        MessageCodec codec = new MessageCodec();
        for (int seed = 0; seed < 300; seed++) {
            RunMap map = RunMap.generate(new Random(seed));
            String line = codec.encode(map.toMessage());
            assertTrue(line.startsWith("RUN_MAP nodes="));
            assertTrue(line.getBytes(StandardCharsets.UTF_8).length <= Protocol.MAX_LINE_BYTES, "seed " + seed);
            Message decoded = codec.decode(line);
            assertEquals(map.nodes(), MapNode.decodeList(decoded.field(Message.NODES).orElseThrow()));
            assertEquals(map.edges(), MapEdge.decodeList(decoded.field(Message.EDGES).orElseThrow()));
        }
    }

    @Test
    void 여러_시드에서_모양이_달라진다() {
        Set<RunMap> maps = new HashSet<>();
        Set<Set<Integer>> eventFloorSets = new HashSet<>();
        for (int seed = 0; seed < 30; seed++) {
            RunMap map = RunMap.generate(new Random(seed));
            maps.add(map);
            eventFloorSets.add(eventFloors(map));
        }
        assertTrue(maps.size() > 5);
        assertTrue(eventFloorSets.size() > 3);
    }

    @Test
    void 시작에서는_1층_전부로_가고_보스_앞뒤는_전부_이어진다() {
        RunMap map = RunMap.generate(new Random(3));
        assertEquals(map.floor(1).stream().map(MapNode::id).toList(), map.next(Message.START));
        assertEquals(List.of("5-1"), map.next(map.floor(4).getFirst().id()));
        assertEquals(map.floor(6).stream().map(MapNode::id).toList(), map.next("5-1"));
        assertEquals(List.of("10-1"), map.next(map.floor(9).getFirst().id()));
        assertEquals(List.of(), map.next("10-1"));
        assertEquals(10, map.node("10-1").floor());
    }

    @Test
    void 손으로_만든_5층_지도는_그대로_동작한다() {
        RunMap map = RunFixtures.MAP;
        assertEquals(List.of("1-1", "1-2"), map.next(Message.START));
        assertEquals(List.of("2-1", "2-2"), map.next("1-2"));
        assertEquals(List.of("3-1"), map.next("2-2"));
        assertEquals(List.of("4-1", "4-2"), map.next("3-1"));
        assertEquals(List.of("5-1"), map.next("4-2"));
        assertEquals(List.of(), map.next("5-1"));
        assertEquals(5, map.node("5-1").floor());
        assertEquals(NodeKind.FINAL_BOSS, map.node("5-1").kind());
    }

    @Test
    void 실제_10층_지도로_판을_시작한다() {
        for (int seed = 0; seed < 20; seed++) {
            RunMap map = RunMap.generate(new Random(seed));
            Run run = new Run(players("가", "나"), map, new Random(seed));
            List<Outgoing> out = accepted(run.start());
            assertEquals(map.toMessage(), out.get(0).message());
            Message state = last(out, MessageType.RUN_STATE);
            assertEquals("0", field(state, Message.FLOOR));
            assertEquals(RunEntries.encodeIds(map.floor(1).stream().map(MapNode::id).toList()),
                    field(state, Message.OPTIONS));
        }
    }

    @Test
    void 실제_10층_전투_지도로_최종보스까지_가면_10층에서_승리한다() {
        List<MapNode> nodes = new ArrayList<>();
        List<MapEdge> edges = new ArrayList<>();
        for (int floor = 1; floor <= RunMap.FINAL_FLOOR; floor++) {
            String id = floor + "-1";
            if (floor == RunMap.MID_BOSS_FLOOR) {
                nodes.add(new MapNode(id, NodeKind.MID_BOSS, MonsterKind.DEKATSUYO));
            } else if (floor == RunMap.FINAL_FLOOR) {
                nodes.add(new MapNode(id, NodeKind.FINAL_BOSS, MonsterKind.ANOKO));
            } else {
                nodes.add(new MapNode(id, NodeKind.BATTLE, MonsterKind.GOBLIN));
            }
            if (floor > 1) {
                edges.add(new MapEdge((floor - 1) + "-1", id));
            }
        }
        Run run = new Run(players("가"), new RunMap(nodes, edges), new Random(1));
        run.start();
        run.vote("가", "1-1");
        List<Outgoing> out = List.of();
        for (int step = 0; step < 20 && !run.phase().isOver(); step++) {
            out = win(run);
        }

        assertEquals(RunPhase.VICTORY, run.phase());
        Message state = last(out, MessageType.RUN_STATE);
        assertEquals("10", field(state, Message.FLOOR));
        assertEquals("10-1", field(state, Message.NODE));
        assertEquals("1-1,2-1,3-1,4-1,5-1,6-1,7-1,8-1,9-1,10-1", field(state, Message.PATH));
    }

    private static List<PlayerEntry> players(String... nicknames) {
        List<PlayerEntry> players = new ArrayList<>();
        for (String nickname : nicknames) {
            players.add(new PlayerEntry(nickname, Character.USAGI, true));
        }
        return players;
    }

    private static Set<Integer> eventFloors(RunMap map) {
        Set<Integer> floors = new HashSet<>();
        for (MapNode node : map.nodes()) {
            if (node.kind().isTeamEvent()) {
                floors.add(node.floor());
            }
        }
        return floors;
    }

    private static void check(RunMap map, int seed) {
        String at = "seed " + seed;
        int total = 0;
        for (int floor = 1; floor <= RunMap.FINAL_FLOOR; floor++) {
            int size = map.floor(floor).size();
            if (floor == RunMap.MID_BOSS_FLOOR || floor == RunMap.FINAL_FLOOR) {
                assertEquals(1, size, at + " floor " + floor);
            } else {
                assertTrue(size >= 2 && size <= 3, at + " floor " + floor);
            }
            total += size;
        }
        assertEquals(total, map.nodes().size(), at);
        assertTrue(map.nodes().stream().allMatch(node -> node.floor() >= 1 && node.floor() <= RunMap.FINAL_FLOOR), at);

        for (MapNode node : map.nodes()) {
            assertTrue(node.id().matches(node.floor() + "-[1-3]"), at);
            if (node.kind() == NodeKind.BATTLE) {
                assertTrue(MonsterKind.normals().contains(node.monster()), at);
            } else if (node.kind().isBattle()) {
                assertNotNull(node.monster(), at);
            } else {
                assertNull(node.monster(), at);
            }
        }
        // 1층: 일반 전투만
        assertTrue(map.floor(1).stream().allMatch(node -> node.kind() == NodeKind.BATTLE), at);
        // 2~4, 6~9층: 일반 전투 1칸 이상 + 전투 아닌 칸 1칸 이상, 보스 없음, 이벤트는 층마다 많아야 1칸
        for (int floor : MIXED_FLOORS) {
            List<MapNode> nodes = map.floor(floor);
            assertTrue(nodes.stream().anyMatch(node -> node.kind() == NodeKind.BATTLE), at);
            assertTrue(nodes.stream().anyMatch(node -> !node.kind().isBattle()), at);
            assertTrue(nodes.stream().noneMatch(node -> node.kind() == NodeKind.MID_BOSS
                    || node.kind() == NodeKind.FINAL_BOSS), at);
            assertTrue(nodes.stream().filter(node -> node.kind().isTeamEvent()).count() <= 1, at);
        }
        // 무작위 이벤트는 3개 층 이상, 중간보스 앞뒤에 하나 이상씩
        Set<Integer> eventFloors = eventFloors(map);
        assertEquals(eventFloors.size(), map.nodes().stream().map(MapNode::kind).filter(NodeKind::isTeamEvent).distinct().count(), at);
        assertTrue(eventFloors.size() >= RunMap.MIN_EVENT_FLOORS, at + " 이벤트 층 " + eventFloors);
        assertTrue(MIXED_FLOORS.containsAll(eventFloors), at);
        assertTrue(eventFloors.stream().anyMatch(floor -> floor < RunMap.MID_BOSS_FLOOR), at);
        assertTrue(eventFloors.stream().anyMatch(floor -> floor > RunMap.MID_BOSS_FLOOR), at);
        // 보스 위치
        assertEquals(List.of(new MapNode("5-1", NodeKind.MID_BOSS, MonsterKind.DEKATSUYO)), map.floor(5), at);
        assertEquals(List.of(new MapNode("10-1", NodeKind.FINAL_BOSS, MonsterKind.ANOKO)), map.floor(10), at);
        assertEquals(1, map.nodes().stream().filter(node -> node.kind() == NodeKind.MID_BOSS).count(), at);
        assertEquals(1, map.nodes().stream().filter(node -> node.kind() == NodeKind.FINAL_BOSS).count(), at);
        // 중간보스 뒤 일반 전투에는 고블린이 없다
        for (int floor = RunMap.MID_BOSS_FLOOR + 1; floor < RunMap.FINAL_FLOOR; floor++) {
            assertTrue(map.floor(floor).stream().noneMatch(node -> node.monster() == MonsterKind.GOBLIN), at);
        }

        // 길: 바로 위 층으로만, 중복 없음
        for (MapEdge edge : map.edges()) {
            assertEquals(map.node(edge.from()).floor() + 1, map.node(edge.to()).floor(), at);
        }
        assertEquals(map.edges().size(), new HashSet<>(map.edges()).size(), at);
        // 층간 분기: 마지막 층 말고는 모든 칸에 나가는 길, 1층 말고는 모든 칸에 들어오는 길
        for (MapNode node : map.nodes()) {
            int floor = node.floor();
            if (floor < RunMap.FINAL_FLOOR) {
                int out = map.next(node.id()).size();
                if (floor == RunMap.MID_BOSS_FLOOR) {
                    assertEquals(map.floor(floor + 1).stream().map(MapNode::id).toList(), map.next(node.id()), at);
                } else if (floor + 1 == RunMap.MID_BOSS_FLOOR || floor + 1 == RunMap.FINAL_FLOOR) {
                    assertEquals(List.of(map.floor(floor + 1).getFirst().id()), map.next(node.id()), at);
                } else {
                    assertTrue(out >= 1 && out <= 2, at + " " + node.id() + " out " + out);
                }
            }
            if (floor > 1) {
                assertTrue(map.edges().stream().anyMatch(edge -> edge.to().equals(node.id())), at + " " + node.id());
            }
        }
        // 두 혼합 층 사이 길은 엇갈리지 않는다
        for (MapEdge a : map.edges()) {
            for (MapEdge b : map.edges()) {
                if (map.node(a.from()).floor() == map.node(b.from()).floor()) {
                    int da = RunEntries.orderOf(a.from()) - RunEntries.orderOf(b.from());
                    int db = RunEntries.orderOf(a.to()) - RunEntries.orderOf(b.to());
                    assertFalse(da * db < 0, at + " 길이 엇갈림 " + a + " " + b);
                }
            }
        }
        // 전체 접근성: 시작에서 모든 칸에 닿고, 모든 칸에서 최종보스에 닿는다
        Set<String> reached = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>(map.next(Message.START));
        while (!queue.isEmpty()) {
            String id = queue.poll();
            if (reached.add(id)) {
                queue.addAll(map.next(id));
            }
        }
        assertEquals(map.nodes().size(), reached.size(), at);
        Set<String> toFinal = new HashSet<>();
        Deque<String> back = new ArrayDeque<>(List.of("10-1"));
        while (!back.isEmpty()) {
            String id = back.poll();
            if (toFinal.add(id)) {
                map.edges().stream().filter(edge -> edge.to().equals(id)).forEach(edge -> back.add(edge.from()));
            }
        }
        assertEquals(map.nodes().size(), toFinal.size(), at + " 최종보스에 닿지 못하는 칸이 있음");
    }
}
