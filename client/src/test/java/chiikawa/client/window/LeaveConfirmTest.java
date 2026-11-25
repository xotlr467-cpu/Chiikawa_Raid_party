package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LeaveConfirmTest {
    @Test void connectScreenLeavesWithoutAsking() {
        assertTrue(LeaveConfirm.of(ScreenState.CONNECT).isEmpty());
    }

    @Test void lobbyTellsThatCharacterAndReadyAreLost() {
        LeaveConfirm confirm = LeaveConfirm.of(ScreenState.LOBBY).orElseThrow();
        assertEquals("방에서 나갈까요?", confirm.title());
        assertTrue(confirm.message().contains("접속 화면"));
        assertTrue(confirm.message().contains("캐릭터"));
        assertTrue(confirm.message().contains("준비"));
    }

    @Test void runningGameWarnsThatThePlayerCannotReturnAndIsDowned() {
        for (ScreenState screen : new ScreenState[] {ScreenState.MAP, ScreenState.BATTLE, ScreenState.CHOICE}) {
            LeaveConfirm confirm = LeaveConfirm.of(screen).orElseThrow();
            assertEquals("게임에서 나갈까요?", confirm.title());
            assertTrue(confirm.message().contains("다시 들어올 수 없"), screen.name());
            assertTrue(confirm.message().contains("쓰러짐"), screen.name());
        }
    }

    @Test void resultPointsToRematchInstead() {
        LeaveConfirm confirm = LeaveConfirm.of(ScreenState.RESULT).orElseThrow();
        assertEquals("결과 화면에서 나갈까요?", confirm.title());
        assertTrue(confirm.message().contains("접속 화면"));
        assertTrue(confirm.message().contains("다시 하기"));
    }
}
