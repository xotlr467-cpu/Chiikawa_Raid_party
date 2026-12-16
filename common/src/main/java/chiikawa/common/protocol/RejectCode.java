package chiikawa.common.protocol;

/** 서버가 요청을 거절할 때 쓰는 코드와 기본 안내 문구. 클라이언트는 코드로 판단하고 문구는 보여주기만 한다. */
public enum RejectCode {
    NOT_FINISHED("경기가 끝난 뒤 다시 할 수 있습니다"),
    BAD_FORMAT("메시지 형식이 올바르지 않습니다"),
    UNKNOWN_COMMAND("알 수 없는 요청입니다"),
    VERSION_MISMATCH("서버와 버전이 다릅니다"),
    ALREADY_JOINED("이미 방에 들어와 있습니다"),
    NICKNAME_INVALID("닉네임은 1~12자의 한글·영문·숫자·_만 쓸 수 있습니다"),
    NICKNAME_TAKEN("이미 사용 중인 닉네임입니다"),
    ROOM_FULL("방이 가득 찼습니다"),
    GAME_IN_PROGRESS("게임이 진행 중입니다"),
    NOT_JOINED("먼저 방에 들어와야 합니다"),
    CHARACTER_INVALID("없는 캐릭터입니다"),
    CHARACTER_TAKEN("이미 선택된 캐릭터입니다"),
    ALREADY_READY("준비를 취소한 뒤 캐릭터를 바꿀 수 있습니다"),
    NO_CHARACTER("캐릭터를 먼저 선택하세요"),
    // 012 방장 시작 (contracts/leader-start-protocol.md)
    NOT_LEADER("방장만 게임을 시작할 수 있습니다"),
    NOT_ALL_READY("모든 참가자가 캐릭터를 고르고 준비해야 시작할 수 있습니다"),
    NOT_IN_BATTLE("아직 전투 중이 아닙니다"),
    BATTLE_OVER("전투가 끝났습니다"),
    NOT_YOUR_TURN("지금은 내 차례가 아닙니다"),
    CARD_NOT_IN_HAND("손패에 없는 카드입니다"),
    NOT_ENOUGH_ENERGY("기력이 부족합니다"),
    TARGET_INVALID("대상을 다시 고르세요"),
    // 004 지도 따라 토벌하기 (contracts/run-protocol.md)
    NOT_VOTING("지금은 길을 고를 때가 아닙니다"),
    NODE_INVALID("갈 수 없는 칸입니다"),
    NOT_CHOOSING("지금은 고를 것이 없습니다"),
    ALREADY_CHOSEN("이미 골랐습니다"),
    OPTION_INVALID("고를 수 없는 항목입니다"),
    // 014 상점
    NOT_ENOUGH_GOLD("골드가 부족합니다"),
    // 027 상점 확장
    RELIC_OWNED("팀 유물이 이미 있습니다"),
    REFRESH_UNAVAILABLE("새로고침은 구매 전에 한 번만 할 수 있습니다"),
    CHAT_EMPTY("채팅 내용을 입력하세요"),
    CHAT_TOO_LONG("채팅은 200자까지 보낼 수 있습니다"),
    CHAT_TOO_FAST("채팅은 1초에 한 번 보낼 수 있습니다"),
    // 019 난이도
    DIFFICULTY_INVALID("없는 난이도입니다"),
    // 029 재접속
    RESUME_BUSY("기존 연결을 확인 중입니다. 잠시 뒤 다시 시도하세요"),
    RESUME_INVALID("돌아갈 자리가 없습니다. 다시 접속하세요");

    private final String defaultMessage;

    RejectCode(String defaultMessage) {
        this.defaultMessage = defaultMessage;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
