package chiikawa.common.protocol;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

/** UTF-8 한 줄 메시지 변환. 입장·캐릭터 등의 게임 규칙 검사는 서버가 맡는다. */
public final class MessageCodec {
    public String encode(Message message) {
        if (message == null || message.type() == null) {
            throw invalid();
        }
        validateHeartbeat(message);
        StringJoiner fields = new StringJoiner("|");
        for (var entry : message.fields().entrySet()) {
            if (!validKey(entry.getKey()) || entry.getValue() == null
                    || entry.getValue().indexOf('|') >= 0 || hasLineBreak(entry.getValue())) {
                throw invalid();
            }
            fields.add(entry.getKey() + "=" + entry.getValue());
        }
        String line = message.type().name() + (message.fields().isEmpty() ? "" : " " + fields);
        checkLength(line);
        return line;
    }

    public Message decode(String line) {
        if (line == null) {
            throw invalid();
        }
        if (line.endsWith("\n")) {
            line = line.substring(0, line.length() - 1);
        }
        if (line.endsWith("\r")) {
            line = line.substring(0, line.length() - 1);
        }
        checkLength(line);
        if (line.isEmpty() || hasLineBreak(line)) {
            throw invalid();
        }
        int space = line.indexOf(' ');
        String command = space < 0 ? line : line.substring(0, space);
        if (!command.matches("[A-Z][A-Z_]*")) {
            throw invalid();
        }
        Map<String, String> fields = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        if (space >= 0) {
            for (String field : line.substring(space + 1).split("\\|", -1)) {
                int equals = field.indexOf('=');
                if (equals <= 0 || !validKey(field.substring(0, equals))) {
                    throw invalid();
                }
                String key = field.substring(0, equals);
                if (!seen.add(key)) {
                    throw invalid();
                }
                fields.put(key, field.substring(equals + 1));
            }
        }
        MessageType type;
        try {
            type = MessageType.valueOf(command);
        } catch (IllegalArgumentException exception) {
            throw new UnknownCommandException(command);
        }
        Set<String> knownKeys = switch (type) {
            case PING, PONG -> Set.of(Message.TOKEN);
            case HELLO -> Set.of(Message.VERSION, Message.NICKNAME, Message.RESUME, Message.SESSION);
            case SELECT -> Set.of(Message.CHARACTER);
            case READY, UNREADY, START, LEAVE, REMATCH -> Set.of();
            case REMATCH_STATE -> Set.of(Message.READY, Message.WAITING);
            case WELCOME -> Set.of(Message.NICKNAME, Message.SESSION);
            case ROOM_STATE -> Set.of(Message.PHASE, Message.PLAYERS, Message.LEADER, Message.DIFFICULTY);
            case DIFFICULTY -> Set.of(Message.DIFFICULTY);
            case GAME_START -> Set.of(Message.PLAYERS);
            case REJECT -> Set.of(Message.REQUEST, Message.CODE, Message.MESSAGE);
            case PLAY -> Set.of(Message.CARD, Message.TARGET);
            case END_TURN -> Set.of();
            case BATTLE_STATE -> Set.of(Message.ROUND, Message.TURN, Message.TIME_LEFT_MS,
                    Message.RESULT, Message.MONSTER, Message.PLAYERS, Message.MONSTER_KIND, Message.BOSS_PHASE, Message.INTENT_TARGET, Message.RESCUE_AVAILABLE);
            case HAND -> Set.of(Message.CARDS);
            // 018: 개인 DECK에는 받는 사람의 골드 잔액이 붙을 수 있다(없으면 예전 서버).
            case DECK -> Set.of(Message.CARDS, Message.GOLD);
            case BATTLE_LOG -> Set.of(Message.ACTOR, Message.ACTION, Message.EFFECTS);
            case BATTLE_END -> Set.of(Message.RESULT);
            case VOTE -> Set.of(Message.NODE);
            case CHOOSE -> Set.of(Message.OPTION);
            case CHAT -> Set.of(Message.TEXT);
            case CHAT_MESSAGE -> Set.of(Message.NICKNAME, Message.TEXT);
            case RUN_MAP -> Set.of(Message.NODES, Message.EDGES);
            case RUN_STATE -> Set.of(Message.PHASE, Message.FLOOR, Message.NODE, Message.PATH, Message.OPTIONS,
                    Message.VOTES, Message.WAITING, Message.TIME_LEFT_MS, Message.TOTAL_ROUNDS, Message.PARTY, Message.RELIC);
            case CHOICES -> Set.of(Message.KIND, Message.OPTIONS, Message.PRICES, Message.GOLD, Message.RELIC, Message.REFRESHED);
            case RUN_LOG -> Set.of(Message.EVENT, Message.TARGET, Message.VALUE);
            case RUN_STATS -> Set.of(Message.PLAYERS, ResultStats.DAMAGE_LEADER,
                    ResultStats.SHIELD_LEADER, ResultStats.HEAL_LEADER);
        };
        fields.keySet().retainAll(knownKeys);
        Message message = new Message(type, fields);
        validateHeartbeat(message);
        return message;
    }

    private static void validateHeartbeat(Message message) {
        if (message.type() != MessageType.PING && message.type() != MessageType.PONG) return;
        String token = message.fields().get(Message.TOKEN);
        if (token == null || !token.matches("[0-9]{1,19}")) throw invalid();
        try { Long.parseLong(token); }
        catch (NumberFormatException exception) { throw invalid(); }
    }

    private static boolean validKey(String key) {
        return key != null && key.matches("[A-Za-z_][A-Za-z0-9_]*");
    }

    private static boolean hasLineBreak(String value) {
        return value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0;
    }

    private static void checkLength(String line) {
        if (line.getBytes(StandardCharsets.UTF_8).length > Protocol.MAX_LINE_BYTES) {
            throw invalid();
        }
    }

    private static MessageFormatException invalid() {
        return new MessageFormatException("메시지 형식이 올바르지 않습니다");
    }
}
