package chiikawa.server.room;

/** 방의 진행 상태. 메시지에는 enum 이름 그대로 쓴다. */
public enum RoomPhase {
    /** 대기 중. 입장·캐릭터 선택·준비 변경이 가능하다. */
    WAITING,
    /** 게임 시작됨. 새 입장과 로비 요청은 거절한다. */
    IN_GAME
}
