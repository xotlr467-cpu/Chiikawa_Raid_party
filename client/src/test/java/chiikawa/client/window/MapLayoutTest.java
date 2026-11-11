package chiikawa.client.window;

import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.common.protocol.RunEntries.Vote;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MapLayoutTest {
    private static MapNode battle(String id) {
        return new MapNode(id, NodeKind.BATTLE, MonsterKind.GOBLIN);
    }

    private static final List<MapNode> NODES = List.of(
            battle("1-1"), battle("1-2"), battle("1-3"),
            new MapNode("2-1", NodeKind.REST, null), battle("2-2"),
            new MapNode("3-1", NodeKind.MID_BOSS, MonsterKind.DEKATSUYO),
            battle("4-1"), new MapNode("4-2", NodeKind.UPGRADE, null),
            new MapNode("5-1", NodeKind.FINAL_BOSS, MonsterKind.ANOKO));

    private static MapLayout make(List<MapNode> nodes) {
        return MapLayout.calculate(nodes, List.of(), "START", List.of(), List.of("1-1", "1-2", "1-3"), List.of());
    }

    @Test void centersOneTwoAndThreeNodesAndStacksFloorsBottomToTop() {
        var layout = make(NODES);
        assertEquals(new MapLayout.Point(0.25, 1), layout.node("1-1").position());
        assertEquals(new MapLayout.Point(0.5, 1), layout.node("1-2").position());
        assertEquals(new MapLayout.Point(0.75, 1), layout.node("1-3").position());
        assertEquals(1.0 / 3, layout.node("2-1").position().x(), 0.000001);
        assertEquals(2.0 / 3, layout.node("2-2").position().x(), 0.000001);
        assertEquals(0.75, layout.node("2-1").position().y());
        assertEquals(new MapLayout.Point(0.5, 0.5), layout.node("3-1").position());
        assertEquals(0.25, layout.node("4-1").position().y());
        assertEquals(new MapLayout.Point(0.5, 0), layout.node("5-1").position());
        assertEquals(NODES.getLast(), layout.node("5-1").node());
    }

    @Test void positionDoesNotDependOnPayloadOrder() {
        var reversed = new ArrayList<>(NODES.reversed());
        assertEquals(make(NODES), make(reversed));
    }

    @Test void usesOnlyServerOptionsAndGivesCurrentPositionPriorityOverPath() {
        var layout = MapLayout.calculate(NODES, List.of(), "2-1", List.of("1-2", "2-1"), List.of("3-1"), List.of());
        assertEquals(MapLayout.State.CURRENT, layout.node("2-1").state());
        assertEquals(MapLayout.State.VISITED, layout.node("1-2").state());
        assertEquals(MapLayout.State.AVAILABLE, layout.node("3-1").state());
        assertEquals(MapLayout.State.LOCKED, layout.node("2-2").state());
        assertEquals(MapLayout.State.LOCKED, layout.node("1-1").state());
        var ended = MapLayout.calculate(NODES, List.of(), "5-1", List.of("1-2", "2-1", "3-1", "4-1", "5-1"), List.of(), List.of());
        assertTrue(ended.nodes().stream().noneMatch(node -> node.state() == MapLayout.State.AVAILABLE));
        assertEquals(MapLayout.State.CURRENT, ended.node("5-1").state());
    }

    @Test void groupsVotesInReceivedOrderAndRecomputesWithoutChangingOldLayout() {
        var votes = new ArrayList<>(List.of(new Vote("jy", "1-2"), new Vote("ts", "1-1"), new Vote("guest", "1-2")));
        var original = MapLayout.calculate(NODES, List.of(), "START", List.of(), List.of("1-1", "1-2"), votes);
        assertEquals(List.of("jy", "guest"), original.node("1-2").voters());
        assertEquals(List.of("ts"), original.node("1-1").voters());
        assertEquals(List.of(), original.node("1-3").voters());
        votes.clear();
        var updated = MapLayout.calculate(NODES, List.of(), "START", List.of(), List.of("1-1", "1-2"), List.of(new Vote("jy", "1-1")));
        assertEquals(List.of("jy"), updated.node("1-1").voters());
        assertTrue(updated.node("1-2").voters().isEmpty());
        assertEquals(List.of("jy", "guest"), original.node("1-2").voters());
        assertThrows(UnsupportedOperationException.class, () -> original.node("1-2").voters().clear());
    }

    @Test void edgesUseExactNodeCentersAndResultsAreImmutable() {
        var nodes = new ArrayList<>(NODES);
        var edges = new ArrayList<>(List.of(new MapEdge("1-1", "2-1"), new MapEdge("2-1", "3-1")));
        var layout = MapLayout.calculate(nodes, edges, "START", List.of(), List.of(), List.of());
        var line = layout.edges().getFirst();
        assertEquals(edges.getFirst(), line.edge());
        assertEquals(layout.node("1-1").position(), line.from());
        assertEquals(layout.node("2-1").position(), line.to());
        assertEquals(layout.node("3-1").position(), layout.edges().getLast().to());
        nodes.clear(); edges.clear();
        assertEquals(9, layout.nodes().size());
        assertEquals(2, layout.edges().size());
        assertThrows(UnsupportedOperationException.class, () -> layout.nodes().clear());
        assertThrows(UnsupportedOperationException.class, () -> layout.edges().clear());
    }

    @Test void emptyMapBeforeArrivalIsEmptyAndInvalidEdgeIsReported() {
        var empty = make(List.of());
        assertTrue(empty.nodes().isEmpty());
        assertTrue(empty.edges().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> empty.node("1-1"));
        assertThrows(IllegalArgumentException.class, () -> MapLayout.calculate(NODES,
                List.of(new MapEdge("1-1", "2-3")), "START", List.of(), List.of(), List.of()));
    }
}
