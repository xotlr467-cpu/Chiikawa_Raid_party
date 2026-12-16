package chiikawa.common.protocol;

import chiikawa.common.model.Character;
import chiikawa.common.model.Difficulty;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.RunPhase;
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
    // 004 (contracts/run-protocol.md)
    public static final String MONSTER_KIND = "monsterKind";
    public static final String NODE = "node";
    public static final String OPTION = "option";
    public static final String NODES = "nodes";
    public static final String EDGES = "edges";
    public static final String FLOOR = "floor";
    public static final String PATH = "path";
    public static final String OPTIONS = "options";
    public static final String VOTES = "votes";
    public static final String WAITING = "waiting";
    public static final String READY = "ready";
    public static final String TOTAL_ROUNDS = "totalRounds";
    public static final String KIND = "kind";
    public static final String EVENT = "event";
    public static final String VALUE = "value";
    public static final String TEXT = "text";
    public static final String TOKEN = "token";
    // 012 (contracts/leader-start-protocol.md)
    public static final String LEADER = "leader";
    // 013 (contracts/map-party-protocol.md): RUN_STATE의 선택 항목. 없으면 동료 HP를 모르는 것이다.
    public static final String PARTY = "party";
    public static final String RELIC = "relic";
    // 014 상점: CHOICES(kind=SHOP)에만 붙는 선택 항목. 가격은 후보 순서대로, gold는 받는 사람의 잔액.
    public static final String REFRESHED = "refreshed";
    public static final String PRICES = "prices";
    public static final String GOLD = "gold";
    public static final String BOSS_PHASE = "bossPhase";
    /** BATTLE_STATE의 선택 항목: 몬스터가 예고한 한 명 공격의 대상 닉네임. 한 명 공격 예고가 없으면 항목이 없다. */
    public static final String INTENT_TARGET = "intentTarget";
    public static final String RESCUE_AVAILABLE = "rescueAvailable";
    /** PLAY의 카드 번호 대신 보내는 팀 구조 행동. */
    public static final String RESCUE = "RESCUE";
    public static final int RESCUE_COST = 2;
    /** 019: DIFFICULTY 요청과 ROOM_STATE의 선택 항목. ROOM_STATE에 없으면 보통(NORMAL)이다. */
    public static final String DIFFICULTY = "difficulty";
    /** 029 재접속: HELLO의 선택 항목. 값이 {@code 1}이면 서버가 WELCOME에 재접속 비밀 토큰을 담아 준다. */
    public static final String RESUME = "resume";
    /** 029 재접속: WELCOME에서는 서버가 발급한 비밀 토큰, HELLO에서는 재접속에 쓰는 그 토큰. 로그에 남기지 않는다. */
    public static final String SESSION = "session";

    public static Message ping(String token) { return of(MessageType.PING, TOKEN, token); }
    public static Message pong(String token) { return of(MessageType.PONG, TOKEN, token); }

    /** 판을 시작하기 전의 위치. */
    public static final String START = "START";
    /** CHOOSE에서 건너뛰기. */
    public static final String SKIP = "SKIP";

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

    @Override
    public String toString() {
        var visible = new LinkedHashMap<>(fields);
        visible.remove(SESSION);
        return "Message[type=" + type + ", fields=" + visible + "]";
    }

    public Message withField(String key, String value) {
        Map<String, String> updated = new LinkedHashMap<>(fields);
        updated.put(key, value);
        return new Message(type, updated);
    }

    // 클라이언트 → 서버

    public static Message rematch() { return new Message(MessageType.REMATCH); }

    public static Message rematchState(List<String> ready, List<String> waiting) {
        return of(MessageType.REMATCH_STATE, READY, RunEntries.encodeIds(ready), WAITING, RunEntries.encodeIds(waiting));
    }

    public static Message hello(String nickname) {
        return of(MessageType.HELLO, VERSION, String.valueOf(Protocol.VERSION), NICKNAME, nickname);
    }

    /** 029: 재접속 토큰을 받겠다고 알리는 HELLO. 예전 서버는 모르는 항목을 버린다. */
    public static Message helloWithResume(String nickname) {
        return hello(nickname).withField(RESUME, "1");
    }

    /** 029: 서버가 보존한 자리로 돌아가는 HELLO. 토큰이 맞고 닉네임이 그 자리의 주인일 때만 받아 준다. */
    public static Message resumeHello(String nickname, String token) {
        return hello(nickname).withField(SESSION, token);
    }

    public static Message chat(String text) { return of(MessageType.CHAT, TEXT, text); }

    public static Message chatMessage(String nickname, String text) {
        return of(MessageType.CHAT_MESSAGE, NICKNAME, nickname, TEXT, text);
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

    /** 012: 방장이 확인 창에서 예를 고른 뒤에만 보낸다. */
    public static Message start() {
        return new Message(MessageType.START);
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
    /** 004: 끝에 몬스터 종류를 붙인다. */
    public static Message battleState(int round, String turn, long timeLeftMs, String result,
            BattleEntries.MonsterEntry monster, List<BattleEntries.BattlePlayerEntry> players, MonsterKind monsterKind) {
        Map<String, String> fields = new LinkedHashMap<>(
                battleState(round, turn, timeLeftMs, result, monster, players).fields());
        fields.put(MONSTER_KIND, monsterKind.name());
        return new Message(MessageType.BATTLE_STATE, fields);
    }
    public static Message hand(List<BattleEntries.HandCard> cards) {
        return of(MessageType.HAND, CARDS, BattleEntries.HandCard.encodeList(cards));
    }
    public static Message deck(List<BattleEntries.HandCard> cards) {
        return of(MessageType.DECK, CARDS, BattleEntries.HandCard.encodeList(cards));
    }
    /** 018: 개인 덱과 받는 사람의 지금 골드 잔액. */
    public static Message deck(List<BattleEntries.HandCard> cards, int gold) {
        if (gold < 0) throw new IllegalArgumentException("골드가 올바르지 않습니다: " + gold);
        return of(MessageType.DECK, CARDS, BattleEntries.HandCard.encodeList(cards), GOLD, String.valueOf(gold));
    }
    public static Message battleLog(String actor, String action, List<BattleEntries.EffectEntry> effects) {
        return of(MessageType.BATTLE_LOG, ACTOR, actor, ACTION, action, EFFECTS, BattleEntries.EffectEntry.encodeList(effects));
    }
    public static Message battleEnd(String result) { return of(MessageType.BATTLE_END, RESULT, result); }

    // 004 지도 따라 토벌하기

    public static Message vote(String node) { return of(MessageType.VOTE, NODE, node); }
    /** @param option 후보 번호(r1, c7 등) 또는 {@link #SKIP} */
    public static Message choose(String option) { return of(MessageType.CHOOSE, OPTION, option); }
    public static Message runMap(List<RunEntries.MapNode> nodes, List<RunEntries.MapEdge> edges) {
        return of(MessageType.RUN_MAP, NODES, RunEntries.MapNode.encodeList(nodes), EDGES, RunEntries.MapEdge.encodeList(edges));
    }
    public static Message runState(RunPhase phase, int floor, String node, List<String> path, List<String> options,
            List<RunEntries.Vote> votes, List<String> waiting, long timeLeftMs, int totalRounds) {
        return of(MessageType.RUN_STATE, PHASE, phase.name(), FLOOR, String.valueOf(floor), NODE, node,
                PATH, RunEntries.encodeIds(path), OPTIONS, RunEntries.encodeIds(options),
                VOTES, RunEntries.Vote.encodeList(votes), WAITING, RunEntries.encodeIds(waiting),
                TIME_LEFT_MS, String.valueOf(timeLeftMs), TOTAL_ROUNDS, String.valueOf(totalRounds));
    }
    /** 013: 끝에 동료 HP 목록(들어온 순서)을 붙인다. 위 형식은 그대로라 예전 클라이언트는 이 항목을 무시한다. */
    public static Message runState(RunPhase phase, int floor, String node, List<String> path, List<String> options,
            List<RunEntries.Vote> votes, List<String> waiting, long timeLeftMs, int totalRounds,
            List<RunEntries.PartyMember> party) {
        Map<String, String> fields = new LinkedHashMap<>(
                runState(phase, floor, node, path, options, votes, waiting, timeLeftMs, totalRounds).fields());
        fields.put(PARTY, RunEntries.PartyMember.encodeList(party));
        return new Message(MessageType.RUN_STATE, fields);
    }
    public static Message choices(RunEntries.ChoiceKind kind, List<RunEntries.ChoiceOption> options) {
        return of(MessageType.CHOICES, KIND, kind.name(), OPTIONS, RunEntries.ChoiceOption.encodeList(options));
    }
    /** 014: 상점 후보. 가격은 후보와 같은 순서이고, gold는 받는 사람의 지금 잔액이다. */
    public static Message shopChoices(List<RunEntries.ChoiceOption> options, List<Integer> prices, int gold) {
        if (options.size() != prices.size()) throw new IllegalArgumentException("후보와 가격 수가 다릅니다");
        if (gold < 0) throw new IllegalArgumentException("골드가 올바르지 않습니다: " + gold);
        return of(MessageType.CHOICES, KIND, RunEntries.ChoiceKind.SHOP.name(),
                OPTIONS, RunEntries.ChoiceOption.encodeList(options),
                PRICES, RunEntries.encodePrices(prices), GOLD, String.valueOf(gold));
    }
    /** 027: 팀에 유물이 없을 때 상점에서 살 수 있는 팀 유물을 relic 항목으로 붙인다. null이면 붙이지 않는다. */
    public static Message shopChoices(List<RunEntries.ChoiceOption> options, List<Integer> prices, int gold,
            chiikawa.common.model.TeamOffer relic) {
        Message message = shopChoices(options, prices, gold);
        if (relic == null) return message;
        if (!relic.isRelic()) throw new IllegalArgumentException("팀 유물이 아닙니다: " + relic);
        return message.withField(RELIC, relic.name());
    }
    public static Message runLog(RunEntries.LogEvent event, String target, String value) {
        return of(MessageType.RUN_LOG, EVENT, event.name(), TARGET, target, VALUE, value);
    }

    public static Message welcome(String nickname) {
        return of(MessageType.WELCOME, NICKNAME, nickname);
    }

    /**
     * 방장이 들어온 순서의 첫 사람인 방 상태 (012의 서버 규칙과 같다).
     *
     * @param phase {@code WAITING} 또는 {@code IN_GAME}
     */
    public static Message roomState(String phase, List<PlayerEntry> players) {
        return roomState(phase, players, players.isEmpty() ? "" : players.get(0).nickname());
    }

    /** @param leader 방장 닉네임. 방이 비었으면 빈 문자열 */
    public static Message roomState(String phase, List<PlayerEntry> players, String leader) {
        return of(MessageType.ROOM_STATE, PHASE, phase, PLAYERS, PlayerEntry.encodeList(players), LEADER, leader);
    }

    /**
     * 019: 난이도를 담은 방 상태. 보통(NORMAL)이면 항목을 붙이지 않아 기존 메시지와 똑같다.
     */
    public static Message roomState(String phase, List<PlayerEntry> players, String leader, Difficulty difficulty) {
        Message base = roomState(phase, players, leader);
        return difficulty == null || difficulty == Difficulty.DEFAULT ? base : base.withField(DIFFICULTY, difficulty.name());
    }

    /** 019: 방장이 로비에서 난이도를 바꾸는 요청. */
    public static Message difficulty(Difficulty difficulty) {
        return of(MessageType.DIFFICULTY, DIFFICULTY, difficulty.name());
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
