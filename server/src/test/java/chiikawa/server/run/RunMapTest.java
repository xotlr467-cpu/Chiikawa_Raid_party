package chiikawa.server.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** SC-002: 지도 100개가 모두 data-model 2번 규칙을 지킨다. */
class RunMapTest {

    @Test
    void 지도_100개가_모두_규칙을_지킨다() {
        for (int seed = 0; seed < 100; seed++) {
            check(RunMap.generate(new Random(seed)), seed);
        }
    }

    @Test
    void 같은_시드면_같은_지도이고_한_줄에_들어간다() {
        assertEquals(RunMap.generate(new Random(7)), RunMap.generate(new Random(7)));
        String line = new MessageCodec().encode(RunMap.generate(new Random(7)).toMessage());
        assertTrue(line.startsWith("RUN_MAP nodes="));
    }

    @Test
    void 여러_시드에서_모양이_달라진다() {
        Set<RunMap> maps = new HashSet<>();
        for (int seed = 0; seed < 30; seed++) {
            maps.add(RunMap.generate(new Random(seed)));
        }
        assertTrue(maps.size() > 5);
    }

    @Test
    void 시작에서는_1층_전부로_간다() {
        RunMap map = RunMap.generate(new Random(3));
        assertEquals(map.floor(1).stream().map(MapNode::id).toList(), map.next(Message.START));
        assertEquals(List.of("5-1"), map.next(map.floor(4).getFirst().id()));
        assertEquals(List.of(), map.next("5-1"));
    }

    private static void check(RunMap map, int seed) {
        String at = "seed " + seed;
        int[] sizes = {0, map.floor(1).size(), map.floor(2).size(), map.floor(3).size(), map.floor(4).size(),
                map.floor(5).size()};
        for (int floor : new int[] {1, 2, 4}) {
            assertTrue(sizes[floor] >= 2 && sizes[floor] <= 3, at);
        }
        assertEquals(1, sizes[3], at);
        assertEquals(1, sizes[5], at);
        assertEquals(sizes[1] + sizes[2] + 1 + sizes[4] + 1, map.nodes().size(), at);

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
        assertTrue(map.floor(1).stream().allMatch(node -> node.kind() == NodeKind.BATTLE), at);
        for (int floor : new int[] {2, 4}) {
            List<MapNode> nodes = map.floor(floor);
            assertTrue(nodes.stream().anyMatch(node -> node.kind() == NodeKind.BATTLE), at);
            assertTrue(nodes.stream().anyMatch(node -> !node.kind().isBattle()), at);
            assertTrue(nodes.stream().noneMatch(node -> node.kind() == NodeKind.MID_BOSS
                    || node.kind() == NodeKind.FINAL_BOSS), at);
        }
        assertEquals(1, map.nodes().stream().filter(node ->
                List.of(NodeKind.EVENT, NodeKind.DECK_CAMP, NodeKind.AMBUSH).contains(node.kind())).count(), at);
        assertEquals(new MapNode("3-1", NodeKind.MID_BOSS, MonsterKind.DEKATSUYO), map.floor(3).getFirst(), at);
        assertEquals(new MapNode("5-1", NodeKind.FINAL_BOSS, MonsterKind.ANOKO), map.floor(5).getFirst(), at);

        for (MapEdge edge : map.edges()) {
            assertEquals(map.node(edge.from()).floor() + 1, map.node(edge.to()).floor(), at);
        }
        assertEquals(map.edges().size(), new HashSet<>(map.edges()).size(), at);
        for (MapNode node : map.floor(1)) {
            int out = map.next(node.id()).size();
            assertTrue(out >= 1 && out <= 2, at);
        }
        for (MapNode node : map.floor(2)) {
            assertTrue(map.edges().stream().anyMatch(edge -> edge.to().equals(node.id())), at);
            assertEquals(List.of("3-1"), map.next(node.id()), at);
        }
        assertEquals(map.floor(4).stream().map(MapNode::id).toList(), map.next("3-1"), at);
        for (MapNode node : map.floor(4)) {
            assertEquals(List.of("5-1"), map.next(node.id()), at);
        }
        for (MapEdge a : map.edges()) {
            for (MapEdge b : map.edges()) {
                if (map.node(a.from()).floor() == 1 && map.node(b.from()).floor() == 1) {
                    int da = order(a.from()) - order(b.from());
                    int db = order(a.to()) - order(b.to());
                    assertFalse(da * db < 0, at + " 길이 엇갈림 " + a + " " + b);
                }
            }
        }

        Set<String> reached = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>(map.next(Message.START));
        while (!queue.isEmpty()) {
            String id = queue.poll();
            if (reached.add(id)) {
                queue.addAll(map.next(id));
            }
        }
        assertEquals(map.nodes().size(), reached.size(), at);
    }

    private static int order(String id) {
        return id.charAt(2) - '0';
    }
}
