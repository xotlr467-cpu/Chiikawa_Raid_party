package chiikawa.server.room;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.PlayerEntry;

/** 방 안의 플레이어 상태. 연결(소켓)은 모르고 게임 상태만 가진다. 게임 스레드에서만 바꾼다. */
final class Player {

    private final String nickname;
    private Character character;
    private boolean ready;
    private int joinOrder;

    Player(String nickname, int joinOrder) {
        this.nickname = nickname;
        this.joinOrder = joinOrder;
    }

    String nickname() {
        return nickname;
    }

    /** 고른 캐릭터. 아직 고르지 않았으면 null. */
    Character character() {
        return character;
    }

    void setCharacter(Character character) {
        this.character = character;
    }

    boolean ready() {
        return ready;
    }

    void setReady(boolean ready) {
        this.ready = ready;
    }

    /** 들어온 순서 (1, 2, 3). 다음 기능의 턴 순서 기준이다. */
    int joinOrder() {
        return joinOrder;
    }

    void setJoinOrder(int joinOrder) {
        this.joinOrder = joinOrder;
    }

    PlayerEntry toEntry() {
        return new PlayerEntry(nickname, character, ready);
    }
}
