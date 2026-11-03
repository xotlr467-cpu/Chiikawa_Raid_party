package chiikawa.common.protocol;

import chiikawa.common.model.Character;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 메시지 하나. 종류와 {@code 키=값} 항목들로 이루어진다. 항목 순서는 넣은 순서대로 유지한다.
 * 한 줄 문자열과의 변환은 MessageCodec이 맡는다.
 */
public record Message(MessageType type, Map<String, String> fields) {

    // 항목 키 (contracts/protocol.md)
    public static final String VERSION = "version";
    public static final String NICKNAME = "nickname";
    public static final String CHARACTER = "character";
    public static final String PHASE = "phase";
    public static final String PLAYERS = "players";
    public static final String REQUEST = "request";
    public static final String CODE = "code";
    public static final String MESSAGE = "message";
    public static final String CARD = "card";
    public static final String TARGET = "target";
    public static final String ROUND = "round";
    public static final String TURN = "turn";
    public static final String TIME_LEFT_MS = "timeLeftMs";
    public static final String RESULT = "result";
    public static final String MONSTER = "monster";
    public static final String CARDS = "cards";
    public static final String ACTOR = "actor";
    public static final String ACTION = "action";
    public static final String EFFECTS = "effects";

    /** 거절한 요청의 종류를 읽을 수 없을 때 request 항목에 넣는 값. */
    public static final String UNKNOWN_REQUEST = "UNKNOWN";

    public Message {
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    public Message(MessageType type) {
        this(type, Map.of());
    }

    public Optional<String> field(String key) {
        return Optional.ofNullable(fields.get(key));
    }

    // 클라이언트 → 서버

    public static Message hello(String nickname) {
        return of(MessageType.HELLO, VERSION, String.valueOf(Protocol.VERSION), NICKNAME, nickname);
    }

    public static Message select(Character character) {
        return of(MessageType.SELECT, CHARACTER, character.name());
    }

    public static Message ready() {
        return new Message(MessageType.READY);
    }

    public static Message unready() {
        return new Message(MessageType.UNREADY);
    }

    public static Message leave() {
        return new Message(MessageType.LEAVE);
    }

    // 서버 → 클라이언트

    public static Message play(String cardId) { return of(MessageType.PLAY, CARD, cardId); }
    public static Message play(String cardId, String target) { return of(MessageType.PLAY, CARD, cardId, TARGET, target); }
    public static Message endTurn() { return new Message(MessageType.END_TURN); }
    public static Message battleState(int round, String turn, long timeLeftMs, String result,
            BattleEntries.MonsterEntry monster, List<BattleEntries.BattlePlayerEntry> players) {
        return of(MessageType.BATTLE_STATE, ROUND, String.valueOf(round), TURN, turn,
                TIME_LEFT_MS, String.valueOf(timeLeftMs), RESULT, result, MONSTER, monster.encode(),
                PLAYERS, BattleEntries.BattlePlayerEntry.encodeList(players));
    }
    public static Message hand(List<BattleEntries.HandCard> cards) {
        return of(MessageType.HAND, CARDS, BattleEntries.HandCard.encodeList(cards));
    }
    public static Message battleLog(String actor, String action, List<BattleEntries.EffectEntry> effects) {
        return of(MessageType.BATTLE_LOG, ACTOR, actor, ACTION, action, EFFECTS, BattleEntries.EffectEntry.encodeList(effects));
    }
    public static Message battleEnd(String result) { return of(MessageType.BATTLE_END, RESULT, result); }

    public static Message welcome(String nickname) {
        return of(MessageType.WELCOME, NICKNAME, nickname);
    }

    /** @param phase {@code WAITING} 또는 {@code IN_GAME} */
    public static Message roomState(String phase, List<PlayerEntry> players) {
        return of(MessageType.ROOM_STATE, PHASE, phase, PLAYERS, PlayerEntry.encodeList(players));
    }

    public static Message gameStart(List<PlayerEntry> players) {
        return of(MessageType.GAME_START, PLAYERS, PlayerEntry.encodeList(players));
    }

    public static Message reject(MessageType request, RejectCode code, String message) {
        return reject(request.name(), code, message);
    }

    /**
     * 종류를 알 수 없는 요청(BAD_FORMAT, UNKNOWN_COMMAND)의 거절. request에는 받은 줄의 종류 단어를,
     * 읽을 수 없으면 {@link #UNKNOWN_REQUEST}를 넣는다.
     */
    public static Message reject(String request, RejectCode code) {
        return reject(request, code, code.defaultMessage());
    }

    private static Message reject(String request, RejectCode code, String message) {
        return of(MessageType.REJECT, REQUEST, request, CODE, code.name(), MESSAGE, message);
    }

    /** 코드의 기본 안내 문구로 거절 메시지를 만든다. */
    public static Message reject(MessageType request, RejectCode code) {
        return reject(request, code, code.defaultMessage());
    }

    private static Message of(MessageType type, String... keyValues) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            fields.put(keyValues[i], keyValues[i + 1]);
        }
        return new Message(type, fields);
    }
}
