package chiikawa.client.window;

import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.Protocol;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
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

    @Override
    public void start(Stage stage) {
        outbox = new ConnectionOutbox(message -> session.accept(message), () -> session.disconnected());
        session = new GameSession(outbox);
        session.onChange(this::refresh);

        // 화면별 판은 해당 할 일에서 바꾼다: 접속 T015, 로비 T016, 전투 T021, 결과 T029.
        screens.put(ScreenState.CONNECT, new TemporaryConnectScreen());
        screens.put(ScreenState.LOBBY, placeholder("로비",
                () -> "닉네임: " + session.room().nickname() + " · 참가자 " + session.room().players().size() + "명"));
        screens.put(ScreenState.BATTLE, placeholder("전투",
                () -> "라운드 " + session.battle().round() + " · 차례: " + session.battle().turn()));
        screens.put(ScreenState.RESULT, placeholder("결과",
                () -> session.battle().result().equals("VICTORY") ? "승리!" : "패배…"));

        noticeBar.getStyleClass().add("notice");
        noticeBar.setMaxWidth(Double.MAX_VALUE);
        noticeBar.setVisible(false);
        noticeBar.setManaged(false);

        BorderPane root = new BorderPane(center);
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

    private static Screen placeholder(String title, Supplier<String> detail) {
        Label heading = new Label(title);
        heading.getStyleClass().add("screen-title");
        Label body = new Label();
        VBox box = new VBox(16, heading, body);
        box.setAlignment(Pos.CENTER);
        return new Screen() {
            @Override public Node node() { return box; }
            @Override public void refresh() { body.setText(detail.get()); }
        };
    }

    /** 바탕 확인용 임시 접속 판. T015의 ConnectPane으로 바뀐다. */
    private final class TemporaryConnectScreen implements Screen {
        private final TextField host = new TextField("localhost");
        private final TextField port = new TextField(String.valueOf(Protocol.DEFAULT_PORT));
        private final TextField nickname = new TextField();
        private final Button connect = new Button("접속");
        private final VBox box;

        TemporaryConnectScreen() {
            Label heading = new Label("먼작귀 토벌대");
            heading.getStyleClass().add("screen-title");
            nickname.setPromptText("닉네임 (1~12자)");
            HBox fields = new HBox(8, host, port, nickname, connect);
            fields.setAlignment(Pos.CENTER);
            box = new VBox(24, heading, fields);
            box.setAlignment(Pos.CENTER);
            box.setPadding(new Insets(24));
            connect.setOnAction(event -> {
                int portNumber;
                try {
                    portNumber = Integer.parseInt(port.getText().trim());
                } catch (NumberFormatException exception) {
                    return;
                }
                String address = host.getText().trim();
                connect.setDisable(true);
                outbox.connect(address, portNumber, Message.hello(nickname.getText().trim()),
                        failure -> session.connectFailed(address, portNumber));
            });
        }

        @Override public Node node() { return box; }

        @Override public void refresh() { connect.setDisable(false); }
    }
}
