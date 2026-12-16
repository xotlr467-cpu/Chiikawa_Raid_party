package chiikawa.server.run;

import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * 한 판의 지도 (004 data-model 2번). 판마다 새로 만들고 판 도중에는 바뀌지 않는다.
 * 칸 번호는 {@code 층-순서}이고, 길은 아래 층에서 위 층으로만 간다.
 */
public record RunMap(List<MapNode> nodes, List<MapEdge> edges) {

    public static final int FLOORS = 10;
    public static final int MID_BOSS_FLOOR = 5;
    public static final int FINAL_FLOOR = 10;
    /** 무작위 이벤트가 놓이는 층 수의 최솟값. */
    public static final int MIN_EVENT_FLOORS = 3;
    private static final int MAX_EVENT_FLOORS = 4;
    private static final int MIN_BRANCHES = 2;
    private static final int MAX_BRANCHES = 3;
    private static final List<NodeKind> EVENTS = java.util.Arrays.stream(NodeKind.values()).filter(NodeKind::isTeamEvent).toList();

    public RunMap {
        nodes = List.copyOf(nodes);
        edges = List.copyOf(edges);
    }

    /**
     * 1층 일반 전투 2~3칸, 2~4층·6~9층 2~3칸 혼합(일반 전투 1칸 이상, 전투 아닌 칸 1칸 이상),
     * 5층 중간보스(데카츠요), 10층 최종보스(아노코).
     * 무작위 이벤트는 혼합 층 중 3~4개 층에 한 칸씩 놓되, 중간보스 앞뒤에 각각 1개 층 이상 둔다.
     * 혼합 층끼리의 길은 서로 엇갈리지 않게 놓고, 보스 층은 바로 아래·위 층 전부와 잇는다.
     */
    public static RunMap generate(Random random) {
        Set<Integer> eventFloors = eventFloors(random);
        List<NodeKind> events = new ArrayList<>(EVENTS);
        Collections.shuffle(events, random);
        List<List<MapNode>> floors = new ArrayList<>();
        floors.add(List.of());
        for (int floor = 1; floor <= FINAL_FLOOR; floor++) {
            if (floor == 1) {
                floors.add(battleFloor(floor, random));
            } else if (floor == MID_BOSS_FLOOR) {
                floors.add(List.of(new MapNode(floor + "-1", NodeKind.MID_BOSS, MonsterKind.DEKATSUYO)));
            } else if (floor == FINAL_FLOOR) {
                floors.add(List.of(new MapNode(floor + "-1", NodeKind.FINAL_BOSS, MonsterKind.ANOKO)));
            } else {
                floors.add(mixedFloor(floor, random, eventFloors.contains(floor) ? events.removeFirst() : null));
            }
        }
        List<MapNode> nodes = new ArrayList<>();
        List<MapEdge> edges = new ArrayList<>();
        for (int floor = 1; floor <= FINAL_FLOOR; floor++) {
            nodes.addAll(floors.get(floor));
            if (floor < FINAL_FLOOR) {
                edges.addAll(branchEdges(floors.get(floor), floors.get(floor + 1), random));
            }
        }
        return new RunMap(nodes, edges);
    }

    /** 혼합 층(2~4, 6~9) 가운데 이벤트를 놓을 층. 중간보스 앞뒤에 하나씩은 꼭 있다. */
    private static Set<Integer> eventFloors(Random random) {
        List<Integer> before = new ArrayList<>();
        List<Integer> after = new ArrayList<>();
        for (int floor = 2; floor < FINAL_FLOOR; floor++) {
            if (floor < MID_BOSS_FLOOR) {
                before.add(floor);
            } else if (floor > MID_BOSS_FLOOR) {
                after.add(floor);
            }
        }
        Collections.shuffle(before, random);
        Collections.shuffle(after, random);
        Set<Integer> chosen = new TreeSet<>();
        chosen.add(before.removeFirst());
        chosen.add(after.removeFirst());
        List<Integer> rest = new ArrayList<>(before);
        rest.addAll(after);
        Collections.shuffle(rest, random);
        int count = MIN_EVENT_FLOORS + random.nextInt(MAX_EVENT_FLOORS - MIN_EVENT_FLOORS + 1);
        for (int i = 0; chosen.size() < count; i++) {
            chosen.add(rest.get(i));
        }
        return chosen;
    }

    public MapNode node(String id) {
        return nodes.stream().filter(node -> node.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("없는 칸: " + id));
    }

    public List<MapNode> floor(int floor) {
        return nodes.stream().filter(node -> node.floor() == floor).toList();
    }

    /** 칸에서 갈 수 있는 다음 칸 번호들 (칸 순서대로). 시작 위치({@code START})에서는 1층 전부. */
    public List<String> next(String id) {
        if (id.equals(Message.START)) {
            return floor(1).stream().map(MapNode::id).toList();
        }
        return nodes.stream()
                .filter(node -> edges.contains(new MapEdge(id, node.id())))
                .map(MapNode::id)
                .toList();
    }

    public Message toMessage() {
        return Message.runMap(nodes, edges);
    }

    private static int branches(Random random) {
        return MIN_BRANCHES + random.nextInt(MAX_BRANCHES - MIN_BRANCHES + 1);
    }

    private static MonsterKind normalMonster(int floor, Random random) {
        List<MonsterKind> normals = switch (floor) {
            case 1 -> List.of(MonsterKind.GOBLIN, MonsterKind.CHIMERA, MonsterKind.ACORN);
            default -> floor > MID_BOSS_FLOOR
                    ? List.of(MonsterKind.CHIMERA, MonsterKind.ACORN, MonsterKind.SPORE)
                    : MonsterKind.normals();
        };
        return normals.get(random.nextInt(normals.size()));
    }

    private static List<MapNode> battleFloor(int floor, Random random) {
        List<MapNode> nodes = new ArrayList<>();
        int count = branches(random);
        for (int i = 1; i <= count; i++) {
            nodes.add(new MapNode(floor + "-" + i, NodeKind.BATTLE, normalMonster(floor, random)));
        }
        return nodes;
    }

    private static List<MapNode> mixedFloor(int floor, Random random, NodeKind event) {
        int count = branches(random);
        List<NodeKind> kinds = new ArrayList<>();
        kinds.add(NodeKind.BATTLE);
        kinds.add(event != null ? event : restOrUpgrade(random));
        if (floor == 3 || floor == 8) kinds.add(NodeKind.CHEST);
        if (floor == 4 || floor == 7) kinds.add(NodeKind.SHOP);
        count = Math.max(count, kinds.size());
        List<NodeKind> any = List.of(NodeKind.BATTLE, NodeKind.REST, NodeKind.UPGRADE);
        while (kinds.size() < count) {
            kinds.add(any.get(random.nextInt(any.size())));
        }
        Collections.shuffle(kinds, random);
        List<MapNode> nodes = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            NodeKind kind = kinds.get(i);
            nodes.add(new MapNode(floor + "-" + (i + 1), kind, kind == NodeKind.BATTLE ? normalMonster(floor, random) : null));
        }
        return nodes;
    }

    private static NodeKind restOrUpgrade(Random random) {
        return random.nextBoolean() ? NodeKind.REST : NodeKind.UPGRADE;
    }

    /**
     * 아래 칸마다 위 칸 1~2개로 가는 길. 위 칸은 모두 들어오는 길이 하나 이상이고, 길끼리 엇갈리지 않는다.
     * 칸을 같은 비율의 위치에 놓았다고 보고 가장 가까운 칸부터 잇는다.
     */
    private static List<MapEdge> branchEdges(List<MapNode> lower, List<MapNode> upper, Random random) {
        List<int[]> links = new ArrayList<>();
        for (int i = 0; i < lower.size(); i++) {
            addLink(links, i, nearest(i, lower.size(), upper.size()));
        }
        for (int j = 0; j < upper.size(); j++) {
            final int target = j;
            if (links.stream().noneMatch(link -> link[1] == target)) {
                addLink(links, nearest(j, upper.size(), lower.size()), j);
            }
        }
        for (int i = 0; i < lower.size(); i++) {
            final int from = i;
            List<int[]> mine = links.stream().filter(link -> link[0] == from).toList();
            if (mine.size() == 1 && random.nextBoolean()) {
                int j = mine.getFirst()[1] + (random.nextBoolean() ? 1 : -1);
                if (j >= 0 && j < upper.size() && links.stream().noneMatch(link -> crosses(link, from, j))) {
                    addLink(links, i, j);
                }
            }
        }
        links.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));
        return links.stream().map(link -> new MapEdge(lower.get(link[0]).id(), upper.get(link[1]).id())).toList();
    }

    private static int nearest(int index, int count, int otherCount) {
        if (count == 1 || otherCount == 1) {
            return 0;
        }
        return (int) Math.round((double) index * (otherCount - 1) / (count - 1));
    }

    private static void addLink(List<int[]> links, int from, int to) {
        if (links.stream().noneMatch(link -> link[0] == from && link[1] == to)) {
            links.add(new int[] {from, to});
        }
    }

    private static boolean crosses(int[] link, int from, int to) {
        return (link[0] - from) * (link[1] - to) < 0;
    }
}
