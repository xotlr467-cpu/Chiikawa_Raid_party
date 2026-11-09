package chiikawa.common.protocol;

import static chiikawa.common.protocol.BattleEntries.decodeEntries;
import static chiikawa.common.protocol.BattleEntries.encodeEntries;
import static chiikawa.common.protocol.BattleEntries.fields;
import static chiikawa.common.protocol.BattleEntries.join;
import static chiikawa.common.protocol.BattleEntries.validateField;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import java.util.List;
import java.util.Objects;

/**
 * 지도 규약(004 contracts/run-protocol.md)의 콜론/쉼표 목록 변환. 형식이 틀리면 IllegalArgumentException.
 * 지도 모양이 규칙에 맞는지는 서버가 지도를 만들 때 지킨다.
 */
public final class RunEntries {

    /** 칸 번호 형식 {@code 층-순서}. 층과 순서는 1~9. */
    private static final String NODE_ID = "[1-9]-[1-9]";
    private static final String NO_MONSTER = "-";

    private RunEntries() {
    }

    /** 보상 또는 강화 선택. */
    public enum ChoiceKind { REWARD, UPGRADE }

    /** 판 기록의 종류. */
    public enum LogEvent { MOVE, HEAL, REVIVE, GAIN, UPGRADE, SKIP }

    /** 지도 칸. 몬스터는 싸우는 칸에만 있다. */
    public record MapNode(String id, NodeKind kind, MonsterKind monster) {
        public MapNode {
            checkNodeId(id);
            Objects.requireNonNull(kind, "kind");
            if (kind.isBattle() != (monster != null)) {
                throw new IllegalArgumentException("싸우는 칸에만 몬스터가 있습니다: " + id);
            }
        }
        public int floor() { return floorOf(id); }
        public String encode() { return join(id, kind, monster == null ? NO_MONSTER : monster); }
        public static MapNode decode(String text) {
            String[] f = fields(text, 3);
            return new MapNode(f[0], NodeKind.valueOf(f[1]), f[2].equals(NO_MONSTER) ? null : MonsterKind.valueOf(f[2]));
        }
        public static String encodeList(List<MapNode> entries) { return encodeEntries(entries, MapNode::encode); }
        public static List<MapNode> decodeList(String text) { return decodeEntries(text, MapNode::decode); }
    }

    /** 아래 층 칸에서 위 층 칸으로 가는 길. */
    public record MapEdge(String from, String to) {
        public MapEdge {
            checkNodeId(from);
            checkNodeId(to);
        }
        public String encode() { return join(from, to); }
        public static MapEdge decode(String text) { String[] f = fields(text, 2); return new MapEdge(f[0], f[1]); }
        public static String encodeList(List<MapEdge> entries) { return encodeEntries(entries, MapEdge::encode); }
        public static List<MapEdge> decodeList(String text) { return decodeEntries(text, MapEdge::decode); }
    }

    /** 한 사람의 투표. */
    public record Vote(String nickname, String node) {
        public Vote {
            validateField(nickname);
            checkNodeId(node);
        }
        public String encode() { return join(nickname, node); }
        public static Vote decode(String text) { String[] f = fields(text, 2); return new Vote(f[0], f[1]); }
        public static String encodeList(List<Vote> entries) { return encodeEntries(entries, Vote::encode); }
        public static List<Vote> decodeList(String text) { return decodeEntries(text, Vote::decode); }
    }

    /** 보상(r1~r3) 또는 강화(내 덱 카드 번호) 후보 하나. */
    public record ChoiceOption(String id, CardRef card) {
        public ChoiceOption {
            validateField(id);
            Objects.requireNonNull(card, "card");
        }
        public String encode() { return join(id, card.key()); }
        public static ChoiceOption decode(String text) {
            String[] f = fields(text, 2);
            return new ChoiceOption(f[0], CardRef.parse(f[1]));
        }
        public static String encodeList(List<ChoiceOption> entries) { return encodeEntries(entries, ChoiceOption::encode); }
        public static List<ChoiceOption> decodeList(String text) { return decodeEntries(text, ChoiceOption::decode); }
    }

    /** 칸 번호나 닉네임의 쉼표 목록. */
    public static String encodeIds(List<String> ids) {
        return encodeEntries(ids, id -> {
            validateField(id);
            return id;
        });
    }

    public static List<String> decodeIds(String text) {
        return decodeEntries(text, id -> {
            validateField(id);
            return id;
        });
    }

    /** 칸 번호의 층. */
    public static int floorOf(String nodeId) {
        checkNodeId(nodeId);
        return nodeId.charAt(0) - '0';
    }

    private static void checkNodeId(String id) {
        if (id == null || !id.matches(NODE_ID)) {
            throw new IllegalArgumentException("칸 번호가 올바르지 않습니다: " + id);
        }
    }
}
