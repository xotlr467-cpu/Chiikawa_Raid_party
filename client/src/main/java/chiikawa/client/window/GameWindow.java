package chiikawa.client.window;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * 그래픽 화면 창. GameSession이 정한 화면을 가운데에 보이고, 위쪽에 알림 한 줄을 둔다.
 * 화면 요소는 화면 스레드에서만 바꾼다. 통신은 ConnectionOutbox가 맡는다.
 */
public final class GameWindow extends Application {
    static final double WIDTH = 1280;
    static final double HEIGHT = 720;
    static final Duration NOTICE_TIME = Duration.seconds(4);

    /** 화면 하나. 상태가 바뀔 때마다 refresh가 불린다. */
    interface Screen {
        Node node();
        void refresh();
    }

    private ConnectionOutbox outbox;
    private GameSession session;
    private final Map<ScreenState, Screen> screens = new EnumMap<>(ScreenState.class);
    private final StackPane center = new StackPane();
    private final Label noticeBar = new Label();
    private final PauseTransition noticeTimer = new PauseTransition(NOTICE_TIME);
    private ScreenState shown;
    private Notice shownNotice;
    private ChatPane chat;

    @Override
    public void start(Stage stage) {
        outbox = new ConnectionOutbox(message -> session.accept(message), () -> session.disconnected(),
                (host, port) -> session.connectFailed(host, port));
        session = new GameSession(outbox);
        session.onChange(this::refresh);
        ImageCatalog images = new ImageCatalog();

        screens.put(ScreenState.CONNECT, new ConnectPane(session, images));
        screens.put(ScreenState.LOBBY, new LobbyPane(session, images));
        screens.put(ScreenState.MAP, new MapPane(session));
        screens.put(ScreenState.CHOICE, new ChoicePane(session, images));
        screens.put(ScreenState.BATTLE, new BattlePane(session, images));
        screens.put(ScreenState.RESULT, new ResultPane(session, images));

        noticeBar.getStyleClass().add("notice");
        noticeBar.setMaxWidth(Double.MAX_VALUE);
        noticeBar.setVisible(false);
        noticeBar.setManaged(false);

        // 채팅은 게임 화면과 다른 영역에 둔다. 큰 전투·기록·손패는 위 영역에서 스크롤한다.
        center.setMinSize(WIDTH, HEIGHT - 40);
        ScrollPane gameArea = new ScrollPane(center);
        gameArea.setFitToWidth(true);
        gameArea.setFitToHeight(true);
        gameArea.setPannable(false);
        chat = new ChatPane(session);
        BorderPane root = new BorderPane(gameArea);
        root.setBottom(chat);
        root.setTop(noticeBar);

        Scene scene = new Scene(root, WIDTH, HEIGHT);
        scene.getStylesheets().add(Objects.requireNonNull(
                GameWindow.class.getResource("/window/game.css"), "window/game.css").toExternalForm());
        stage.setTitle("먼작귀 토벌대");
        stage.setMinWidth(WIDTH);
        stage.setMinHeight(HEIGHT);
        stage.setScene(scene);
        refresh();
        stage.show();
    }

    @Override
    public void stop() {
        // 창을 닫으면 접속 중일 때 LEAVE를 보내고 연결을 닫는다(FR-019).
        if (outbox != null) {
            outbox.shutdown();
        }
    }

    private void refresh() {
        ScreenState current = session.screen();
        Screen screen = screens.get(current);
        if (current != shown) {
            center.getChildren().setAll(screen.node());
            shown = current;
        }
        screen.refresh();
        chat.refresh();
        showNotice(session.notice().orElse(null));
    }

    private void showNotice(Notice notice) {
        if (notice == shownNotice) {
            return;
        }
        shownNotice = notice;
        noticeTimer.stop();
        noticeBar.getStyleClass().removeIf(style -> style.startsWith("notice-"));
        if (notice == null) {
            noticeBar.setVisible(false);
            noticeBar.setManaged(false);
            return;
        }
        noticeBar.setText(notice.text());
        noticeBar.getStyleClass().add("notice-" + notice.kind().name().toLowerCase());
        noticeBar.setVisible(true);
        noticeBar.setManaged(true);
        if (notice.expires()) {
            // 4초 뒤 사라진다(FR-015). 그 사이 새 알림이 왔으면 GameSession이 새 알림을 남긴다.
            noticeTimer.setOnFinished(event -> session.clearNotice(notice));
            noticeTimer.playFromStart();
        }
    }
}
