package chiikawa.client.window;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.transform.Scale;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * 그래픽 화면 창. 화면 배치는 {@link View}가 맡고, 여기서는 창 크기와 창 닫기만 정한다.
 * 화면 요소는 화면 스레드에서만 바꾼다. 통신은 ConnectionOutbox가 맡는다.
 */
public final class GameWindow extends Application {
    static final double WIDTH = WindowFit.BASE_WIDTH;
    static final double HEIGHT = WindowFit.BASE_HEIGHT;
    static final Duration NOTICE_TIME = Duration.seconds(4);

    /** 화면 하나. 상태가 바뀔 때마다 refresh가 불린다. */
    interface Screen {
        Node node();
        void refresh();
    }

    private ConnectionOutbox outbox;
    private GameSession session;

    @Override
    public void start(Stage stage) {
        outbox = new ConnectionOutbox(message -> session.accept(message), () -> session.disconnected(),
                (host, port) -> session.connectFailed(host, port), value -> session.latencyMeasured(value));
        session = new GameSession(outbox);
        View view = new View(session, new ImageCatalog());

        Scene scene = new Scene(view.root(), WIDTH, HEIGHT);
        View.addStyles(scene.getStylesheets());
        stage.setTitle("먼작귀 토벌대");
        stage.setScene(scene);
        // 로비부터 결과까지는 창 닫기(X)도 나가기 확인을 거친다 (007 FR-005).
        stage.setOnCloseRequest(event -> {
            if (view.confirmsLeave()) {
                event.consume();
                view.requestLeave(stage::close);
            }
        });
        stage.show();
        // 테두리 두께를 더해 창 안쪽이 960×540보다 작아지지 않게 한다 (007 FR-011).
        stage.setMinWidth(WindowFit.MIN_WIDTH + stage.getWidth() - scene.getWidth());
        stage.setMinHeight(WindowFit.MIN_HEIGHT + stage.getHeight() - scene.getHeight());
    }

    @Override
    public void stop() {
        // 창을 닫으면 접속 중일 때 LEAVE를 보내고 연결을 닫는다(FR-019).
        if (outbox != null) {
            outbox.shutdown();
        }
    }

    /**
     * 창 안의 모든 것 (007 contracts/window-layout.md). 화면 여섯 개와 채팅 줄을 1280×720 판에 놓고,
     * 판 전체를 창 크기에 맞는 하나의 배율로 키우거나 줄여 가운데에 둔다. 알림·채팅 목록은 판 위에 겹친다.
     */
    static final class View {
        private final GameSession session;
        private final Map<ScreenState, Screen> screens = new EnumMap<>(ScreenState.class);
        private final StackPane screenArea = new StackPane();
        private final Label noticeBar = new Label();
        private final PauseTransition noticeTimer = new PauseTransition(NOTICE_TIME);
        private final ChatPane chat;
        private final StackPane board = new StackPane();
        private final StackPane root = new StackPane();
        private final Scale scale = new Scale(1, 1, 0, 0);
        private ScreenState shown;
        private Notice shownNotice;
        private Alert leaveDialog;
        private ScreenState leaveScreen;

        View(GameSession session, ImageCatalog images) {
            this.session = session;
            Runnable leave = () -> requestLeave(() -> { });
            screens.put(ScreenState.CONNECT, new ConnectPane(session, images));
            screens.put(ScreenState.LOBBY, new LobbyPane(session, images, leave));
            screens.put(ScreenState.MAP, new MapPane(session, leave));
            screens.put(ScreenState.CHOICE, new ChoicePane(session, images, leave));
            screens.put(ScreenState.BATTLE, new BattlePane(session, images, leave));
            screens.put(ScreenState.RESULT, new ResultPane(session, images, leave));

            // 알림은 판을 밀지 않고 위 가운데에 겹쳐 뜬다. 누를 것이 없어 클릭은 통과시킨다 (007 FR-010).
            noticeBar.getStyleClass().addAll("notice", "notice-toast");
            noticeBar.setWrapText(true);
            noticeBar.setMaxWidth(760);
            noticeBar.setMaxHeight(Region.USE_PREF_SIZE);
            noticeBar.setMouseTransparent(true);
            noticeBar.setVisible(false);

            chat = new ChatPane(session);
            screenArea.setMinSize(0, 0);
            BorderPane frame = new BorderPane(screenArea);
            frame.setBottom(chat.bar());
            StackPane overlay = new StackPane(noticeBar, chat.panel());
            overlay.setPickOnBounds(false);
            StackPane.setAlignment(noticeBar, Pos.TOP_CENTER);
            StackPane.setMargin(noticeBar, new Insets(8, 0, 0, 0));
            StackPane.setAlignment(chat.panel(), Pos.BOTTOM_LEFT);
            StackPane.setMargin(chat.panel(), new Insets(0, 0, ChatPane.PANEL_BOTTOM, 12));

            board.getChildren().addAll(frame, overlay);
            board.setMinSize(WIDTH, HEIGHT);
            board.setPrefSize(WIDTH, HEIGHT);
            board.setMaxSize(WIDTH, HEIGHT);
            board.getStyleClass().add("game-board");
            board.getTransforms().add(scale);
            // Group은 배율이 걸린 판의 크기를 그대로 알려 주어, 여백 StackPane이 판을 가운데에 놓는다.
            root.getChildren().add(new Group(board));
            root.getStyleClass().add("letterbox");
            root.setMinSize(0, 0);
            root.widthProperty().addListener(observable -> fit());
            root.heightProperty().addListener(observable -> fit());

            session.onChange(this::refresh);
            refresh();
        }

        Parent root() {
            return root;
        }

        static void addStyles(List<String> stylesheets) {
            stylesheets.add(Objects.requireNonNull(
                    GameWindow.class.getResource("/window/game.css"), "window/game.css").toExternalForm());
        }

        /** 지금 화면에서 나가려면 확인이 필요한지. 접속 화면은 묻지 않는다. */
        boolean confirmsLeave() {
            return LeaveConfirm.of(session.screen()).isPresent();
        }

        /**
         * 나가기 확인 창을 띄운다 (007 contracts/window-layout.md 4번). 나가기를 고른 때에만 기존 나가기를 하고
         * afterLeave를 부른다. 취소·Esc·Enter·확인 창 닫기는 아무것도 보내지 않는다. 확인 창은 한 번에 하나다.
         */
        void requestLeave(Runnable afterLeave) {
            var confirm = LeaveConfirm.of(session.screen());
            if (confirm.isEmpty() || leaveDialog != null) {
                return;
            }
            ButtonType leave = new ButtonType("나가기", ButtonBar.ButtonData.OK_DONE);
            ButtonType cancel = new ButtonType("취소", ButtonBar.ButtonData.CANCEL_CLOSE);
            Alert dialog = new Alert(Alert.AlertType.CONFIRMATION, confirm.get().message(), leave, cancel);
            dialog.setTitle("나가기 확인");
            dialog.setHeaderText(confirm.get().title());
            if (root.getScene() != null && root.getScene().getWindow() != null) {
                dialog.initOwner(root.getScene().getWindow());
                dialog.initModality(Modality.WINDOW_MODAL);
            }
            addStyles(dialog.getDialogPane().getStylesheets());
            dialog.getDialogPane().getStyleClass().add("leave-dialog");
            Button leaveButton = (Button) dialog.getDialogPane().lookupButton(leave);
            Button cancelButton = (Button) dialog.getDialogPane().lookupButton(cancel);
            leaveButton.setDefaultButton(false);
            leaveButton.getStyleClass().add("danger-button");
            cancelButton.setDefaultButton(true);

            ScreenState openedOn = session.screen();
            leaveDialog = dialog;
            leaveScreen = openedOn;
            dialog.setOnShown(event -> cancelButton.requestFocus());
            dialog.setOnHidden(event -> {
                leaveDialog = null;
                // 그사이 화면이 바뀌었으면(끊김·판 끝남·이동) 나가지 않는다 (007 FR-006).
                if (dialog.getResult() == leave && session.screen() == openedOn) {
                    session.leave();
                    afterLeave.run();
                }
            });
            dialog.show();
        }

        private void fit() {
            double factor = WindowFit.scale(root.getWidth(), root.getHeight());
            scale.setX(factor);
            scale.setY(factor);
        }

        void refresh() {
            ScreenState current = session.screen();
            Screen screen = screens.get(current);
            if (current != shown) {
                screenArea.getChildren().setAll(screen.node());
                shown = current;
            }
            screen.refresh();
            chat.refresh();
            showNotice(session.notice().orElse(null));
            if (leaveDialog != null && current != leaveScreen) {
                // 결과는 취소 버튼으로 정해진다. hidden 처리에서 화면이 바뀐 것을 보고 나가지 않는다.
                leaveDialog.close();
            }
        }

        private void showNotice(Notice notice) {
            if (notice == shownNotice) {
                return;
            }
            shownNotice = notice;
            noticeTimer.stop();
            noticeBar.getStyleClass().removeIf(style -> style.startsWith("notice-") && !style.equals("notice-toast"));
            if (notice == null) {
                noticeBar.setVisible(false);
                return;
            }
            noticeBar.setText(notice.text());
            noticeBar.getStyleClass().add("notice-" + notice.kind().name().toLowerCase());
            noticeBar.setVisible(true);
            if (notice.expires()) {
                // 4초 뒤 사라진다(FR-015). 그 사이 새 알림이 왔으면 GameSession이 새 알림을 남긴다.
                noticeTimer.setOnFinished(event -> session.clearNotice(notice));
                noticeTimer.playFromStart();
            }
        }
    }
}
