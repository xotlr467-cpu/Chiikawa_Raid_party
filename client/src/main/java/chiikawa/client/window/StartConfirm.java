package chiikawa.client.window;

/**
 * 방장 시작 확인 창의 글과 결정 (012 contracts/leader-start-protocol.md). JavaFX를 모른다.
 * 예를 골랐고 그때도 시작할 수 있을 때만 START를 보낸다. 아니요·Esc·Enter(기본 단추가 아니요)·창 닫기는
 * 아무것도 보내지 않는다.
 */
final class StartConfirm {
    static final String TITLE = "게임 시작 확인";
    static final String QUESTION = "게임을 시작하시겠습니까?";
    static final String DETAIL = "모두 준비했습니다.\n시작하면 이번 판에는 새 참가자가 들어올 수 없습니다.";
    static final String YES = "예";
    static final String NO = "아니요";

    private StartConfirm() {
    }

    /**
     * 확인 창이 닫힌 뒤 부른다.
     *
     * @param yes 예를 눌렀는지
     * @return START를 보냈는지
     */
    static boolean decide(GameSession session, boolean yes) {
        return yes && session.startGame();
    }
}
