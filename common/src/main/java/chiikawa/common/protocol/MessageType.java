package chiikawa.common.protocol;

/** 메시지 종류. 한 줄의 맨 앞 단어이다. */
public enum MessageType {
    // 클라이언트 → 서버
    HELLO(true),
    PING(true),
    SELECT(true),
    READY(true),
    UNREADY(true),
    // 012: 방장이 확인한 뒤 보내는 게임 시작 요청
    START(true),
    LEAVE(true),
    PLAY(true),
    END_TURN(true),
    VOTE(true),
    CHOOSE(true),
    CHAT(true),
    REMATCH(true),
    // 019: 방장이 로비에서 난이도를 바꾼다
    DIFFICULTY(true),

    // 서버 → 클라이언트
    WELCOME(false),
    PONG(false),
    ROOM_STATE(false),
    GAME_START(false),
    REJECT(false),
    BATTLE_STATE(false),
    HAND(false),
    DECK(false),
    BATTLE_LOG(false),
    BATTLE_END(false),
    RUN_MAP(false),
    RUN_STATE(false),
    RUN_STATS(false),
    CHOICES(false),
    RUN_LOG(false),
    CHAT_MESSAGE(false),
    REMATCH_STATE(false);

    private final boolean fromClient;

    MessageType(boolean fromClient) {
        this.fromClient = fromClient;
    }

    /** 클라이언트가 서버에 보내는 종류인지. */
    public boolean isFromClient() {
        return fromClient;
    }
}
