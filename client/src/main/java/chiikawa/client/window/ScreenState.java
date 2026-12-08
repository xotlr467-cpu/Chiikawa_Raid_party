package chiikawa.client.window;

/** 지금 보이는 화면 (data-model 1번). */
public enum ScreenState {
    /** 처음, 나가기, 연결 끊김, 입장 거절 후 연결 종료. */
    CONNECT,
    /** WELCOME을 받음. */
    LOBBY,
    MAP,
    EVENT,
    CHOICE,
    /** 첫 BATTLE_STATE를 받음. */
    BATTLE,
    /** 판이 끝남 (RUN_STATE의 VICTORY·DEFEAT, 004). */
    RESULT
}
