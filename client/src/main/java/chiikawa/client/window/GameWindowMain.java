package chiikawa.client.window;

import javafx.application.Application;

/**
 * 창 실행 진입점. Application을 상속한 클래스를 바로 시작 클래스로 쓰면 설치본 실행이
 * "JavaFX 런타임 구성 요소가 없다"로 실패하므로 따로 둔다 (research 2번).
 */
public final class GameWindowMain {
    private GameWindowMain() {}

    public static void main(String[] args) {
        Application.launch(GameWindow.class, args);
    }
}
