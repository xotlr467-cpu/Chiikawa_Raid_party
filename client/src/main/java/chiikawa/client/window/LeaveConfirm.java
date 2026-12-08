package chiikawa.client.window;

import java.util.Optional;

/** 나가기 확인 창의 제목과 안내 (007 data-model 1번). 접속 화면에서는 묻지 않는다. */
record LeaveConfirm(String title, String message) {

    static Optional<LeaveConfirm> of(ScreenState screen) {
        return switch (screen) {
            case CONNECT -> Optional.empty();
            case LOBBY -> Optional.of(new LeaveConfirm("방에서 나갈까요?",
                    "방에서 나가 접속 화면으로 돌아갑니다.\n고른 캐릭터와 준비 상태는 사라집니다."));
            case MAP, EVENT, BATTLE, CHOICE -> Optional.of(new LeaveConfirm("게임에서 나갈까요?",
                    "지금 나가면 이번 판에 다시 들어올 수 없습니다.\n"
                            + "내 캐릭터는 쓰러짐 처리되고, 남은 사람이 없으면 판이 끝납니다."));
            case RESULT -> Optional.of(new LeaveConfirm("결과 화면에서 나갈까요?",
                    "접속 화면으로 돌아갑니다.\n같은 사람들과 다시 하려면 취소하고 다시 하기를 누르세요."));
        };
    }
}
