package chiikawa.common.protocol;

import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;

/** 서버가 확정한 판 전체 통계. 부문 1등은 1부터 시작하며 0이면 없다. */
public record ResultStats(List<Row> players, int damageLeader, int shieldLeader, int healLeader) {
    public static final String DAMAGE_LEADER = "damageLeader";
    public static final String SHIELD_LEADER = "shieldLeader";
    public static final String HEAL_LEADER = "healLeader";

    public ResultStats {
        players = List.copyOf(players);
        if (players.isEmpty() || players.size() > Protocol.MAX_PLAYERS
                || players.stream().map(Row::nickname).distinct().count() != players.size()
                || damageLeader < 0 || damageLeader > players.size()
                || shieldLeader < 0 || shieldLeader > players.size()
                || healLeader < 0 || healLeader > players.size()) {
            throw new IllegalArgumentException("결과 통계 형식이 올바르지 않습니다");
        }
    }

    public record Row(String nickname, boolean left, int damage, int shield, int blocked,
                      int healing, int cards, int downs) {
        public Row {
            if (nickname == null || !Protocol.normalizeNickname(nickname).filter(nickname::equals).isPresent()
                    || damage < 0 || shield < 0 || blocked < 0 || healing < 0 || cards < 0 || downs < 0) {
                throw new IllegalArgumentException("통계 행이 올바르지 않습니다");
            }
        }
        public String encode() {
            return nickname + ":" + (left ? "LEFT" : "ACTIVE") + ":" + damage + ":" + shield + ":"
                    + blocked + ":" + healing + ":" + cards + ":" + downs;
        }
        static Row decode(String text) {
            String[] p = text.split(":", -1);
            if (p.length != 8 || !(p[1].equals("ACTIVE") || p[1].equals("LEFT"))) {
                throw new IllegalArgumentException("통계 행이 올바르지 않습니다");
            }
            return new Row(p[0], p[1].equals("LEFT"), number(p[2]), number(p[3]), number(p[4]),
                    number(p[5]), number(p[6]), number(p[7]));
        }
    }

    public Message toMessage() {
        var fields = new LinkedHashMap<String, String>();
        fields.put(Message.PLAYERS, String.join(",", players.stream().map(Row::encode).toList()));
        fields.put(DAMAGE_LEADER, String.valueOf(damageLeader));
        fields.put(SHIELD_LEADER, String.valueOf(shieldLeader));
        fields.put(HEAL_LEADER, String.valueOf(healLeader));
        return new Message(MessageType.RUN_STATS, fields);
    }

    public static ResultStats fromMessage(Message message) {
        if (message.type() != MessageType.RUN_STATS) throw new IllegalArgumentException("통계 메시지가 아닙니다");
        return new ResultStats(Arrays.stream(required(message, Message.PLAYERS).split(",", -1)).map(Row::decode).toList(),
                number(required(message, DAMAGE_LEADER)), number(required(message, SHIELD_LEADER)),
                number(required(message, HEAL_LEADER)));
    }

    private static String required(Message message, String key) {
        return message.field(key).orElseThrow(() -> new IllegalArgumentException("필수 항목이 없습니다: " + key));
    }
    private static int number(String text) {
        if (!text.matches("[0-9]{1,10}")) throw new IllegalArgumentException("통계 숫자가 올바르지 않습니다");
        return Integer.parseInt(text);
    }
}
