package chiikawa.client.window;

import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.common.protocol.RunEntries.Vote;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable display geometry and state derived solely from received map/run values. */
public record MapLayout(List<Node> nodes, List<Edge> edges) {
    public enum State { VISITED, CURRENT, AVAILABLE, LOCKED }

    /** Normalized centers: x grows rightward, y downward; MapPane supplies pixel margins. */
    public record Point(double x, double y) {}

    public record Node(MapNode node, Point position, State state, List<String> voters) {
        public Node { voters = List.copyOf(voters); }
    }

    public record Edge(MapEdge edge, Point from, Point to) {}

    public MapLayout {
        nodes = List.copyOf(nodes);
        edges = List.copyOf(edges);
    }

    public Node node(String id) {
        return nodes.stream().filter(node -> node.node().id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("지도에 없는 칸입니다: " + id));
    }

    /** Does not infer reachability or decide votes. Only server-supplied options are available. */
    public static MapLayout calculate(List<MapNode> nodes, List<MapEdge> edges, String current,
                                      List<String> path, List<String> options, List<Vote> votes) {
        var ordered = nodes.stream().sorted(Comparator.comparingInt(MapNode::floor)
                .thenComparing(MapNode::id)).toList();
        Map<String, Node> positioned = new LinkedHashMap<>();
        int top = nodes.stream().mapToInt(MapNode::floor).max().orElse(1);
        for (int floor = 1; floor <= top; floor++) {
            int rowFloor = floor;
            var row = ordered.stream().filter(node -> node.floor() == rowFloor).toList();
            for (int index = 0; index < row.size(); index++) {
                var node = row.get(index);
                var point = new Point((index + 1.0) / (row.size() + 1.0), (top - floor) / (double) Math.max(1, top - 1));
                State state = node.id().equals(current) ? State.CURRENT
                        : path.contains(node.id()) ? State.VISITED
                        : options.contains(node.id()) ? State.AVAILABLE : State.LOCKED;
                var voters = votes.stream().filter(vote -> vote.node().equals(node.id()))
                        .map(Vote::nickname).toList();
                positioned.put(node.id(), new Node(node, point, state, voters));
            }
        }
        var lines = new ArrayList<Edge>();
        for (var edge : edges) {
            var from = positioned.get(edge.from());
            var to = positioned.get(edge.to());
            if (from == null || to == null) {
                throw new IllegalArgumentException("지도에 없는 칸을 잇는 길입니다: " + edge);
            }
            lines.add(new Edge(edge, from.position(), to.position()));
        }
        return new MapLayout(List.copyOf(positioned.values()), lines);
    }
}
