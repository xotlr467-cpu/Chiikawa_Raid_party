package chiikawa.common.protocol;

import static chiikawa.common.protocol.BattleEntries.decodeEntries;
import static chiikawa.common.protocol.BattleEntries.encodeEntries;
import static chiikawa.common.protocol.BattleEntries.fields;
import static chiikawa.common.protocol.BattleEntries.join;
import static chiikawa.common.protocol.BattleEntries.validateField;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import java.util.List;
import java.util.Objects;

/**
 * 지도 규약(004 contracts/run-protocol.md)의 콜론/쉼표 목록 변환. 형식이 틀리면 IllegalArgumentException.
 * 지도 모양이 규칙에 맞는지는 서버가 지도를 만들 때 지킨다.
 */
public final class RunEntries {

    /** 칸 번호 형식 {@code 층-순서}. 층은 1~10, 순서는 1~9. */
    private static final String NODE_ID = "(?:[1-9]|10)-[1-9]";
    /** 지도의 가장 높은 층. */
    public static final int MAX_FLOOR = 10;
    private static final String NO_MONSTER = "-";

    private RunEntries() {
    }

    /** 보상·강화·제거 선택 또는 014 상점 구매. */
    public enum ChoiceKind { REWARD, UPGRADE, REMOVE, SHOP }

    /**
     * 판 기록의 종류. 014: {@code GOLD}는 전투 승리로 받은 골드(값은 받은 양),
     * {@code BUY}는 상점 구매(값은 {@code 카드키:가격}).
     * 027: {@code SHOP_SERVICE}는 상점 회복·제거·새로고침·유물 결제(값은 {@code 행동:가격}, 유물은 행동 자리에 유물 이름).
     */
    public enum LogEvent { MOVE, HEAL, REVIVE, GAIN, UPGRADE, REMOVE, SKIP, EVENT_RESULT, CHEST_RELIC, HP_COST, GOLD, BUY, SHOP_SERVICE }

    /** 014: 상점 가격 목록(후보 순서와 같음). 0 이상의 정수 쉼표 목록. */
    public static String encodePrices(List<Integer> prices) {
        return encodeEntries(prices, price -> {
            if (price == null || price < 0) throw new IllegalArgumentException("가격이 올바르지 않습니다: " + price);
            return String.valueOf(price);
        });
    }

    public static List<Integer> decodePrices(String text) {
        return decodeEntries(text, value -> {
            int price = Integer.parseInt(value);
            if (price < 0) throw new IllegalArgumentException("가격이 올바르지 않습니다: " + value);
            return price;
        });
    }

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

    /** 한 사람의 지도 또는 팀 이벤트 투표. */
    public record Vote(String nickname, String node) {
        public Vote {
            validateField(nickname);
            if (!TeamOffer.isKey(node)) {
                checkNodeId(node);
            }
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

    /** 지도에서 보이는 동료 상태. {@code ACTIVE}(싸울 수 있음), {@code DOWN}(HP 0), {@code LEFT}(연결 끊김). */
    public enum MemberState { ACTIVE, DOWN, LEFT }

    /**
     * 013: RUN_STATE의 선택 항목 {@code party}의 한 사람. {@code 닉네임:HP:최대HP:상태}.
     * HP는 서버가 가진 값 그대로이며 클라이언트는 계산하지 않는다.
     */
    public record PartyMember(String nickname, int hp, int maxHp, MemberState state) {
        public PartyMember {
            validateField(nickname);
            Objects.requireNonNull(state, "state");
            if (maxHp <= 0 || hp < 0 || hp > maxHp) {
                throw new IllegalArgumentException("HP가 올바르지 않습니다: " + hp + "/" + maxHp);
            }
            if ((state == MemberState.DOWN) != (hp == 0) && state != MemberState.LEFT) {
                throw new IllegalArgumentException("HP와 상태가 맞지 않습니다: " + nickname);
            }
        }
        public String encode() { return join(nickname, hp, maxHp, state); }
        public static PartyMember decode(String text) {
            String[] f = fields(text, 4);
            return new PartyMember(f[0], Integer.parseInt(f[1]), Integer.parseInt(f[2]), MemberState.valueOf(f[3]));
        }
        public static String encodeList(List<PartyMember> entries) { return encodeEntries(entries, PartyMember::encode); }
        public static List<PartyMember> decodeList(String text) { return decodeEntries(text, PartyMember::decode); }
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
        return Integer.parseInt(nodeId.substring(0, nodeId.indexOf('-')));
    }

    /** 칸 번호의 층 안 순서. */
    public static int orderOf(String nodeId) {
        checkNodeId(nodeId);
        return Integer.parseInt(nodeId.substring(nodeId.indexOf('-') + 1));
    }

    private static void checkNodeId(String id) {
        if (id == null || !id.matches(NODE_ID)) {
            throw new IllegalArgumentException("칸 번호가 올바르지 않습니다: " + id);
        }
    }
}
