package chiikawa.client.window;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.prefs.Preferences;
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
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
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

    /** 효과음 켜고 끄기 단축키. 채팅 입력 중에도 글자를 넣지 않는다. */
    static final KeyCombination SOUND_SHORTCUT = new KeyCodeCombination(KeyCode.M, KeyCombination.SHORTCUT_DOWN);
    private static final String SOUND_PREFERENCE = "soundEffects";

    private ConnectionOutbox outbox;
    private GameSession session;
    private GameAudio audio;

    @Override
    public void start(Stage stage) {
        // Match the monitor's native fractional DPI instead of rendering at an integer scale then shrinking.
        stage.setForceIntegerRenderScale(false);
        outbox = new ConnectionOutbox(message -> session.accept(message), () -> session.disconnected(),
                (host, port) -> session.connectFailed(host, port), value -> session.latencyMeasured(value));
        session = new GameSession(outbox);
        audio = new GameAudio();
        View view = new View(session, new ImageCatalog(), audio, readSoundPreference());

        Scene scene = new Scene(view.root(), WIDTH, HEIGHT);
        View.addStyles(scene.getStylesheets());
        scene.getAccelerators().put(SOUND_SHORTCUT, view::toggleSound);
        stage.setTitle("먼작귀 토벌대");
        var icon = GameWindow.class.getResource("/icons/game-v1.png");
        if (icon != null) stage.getIcons().add(new javafx.scene.image.Image(icon.toExternalForm()));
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
        if (audio != null) {
            audio.close();
        }
    }

    /** 지난번 효과음 설정. 읽을 수 없으면 켠다. */
    private static boolean readSoundPreference() {
        try {
            return Preferences.userNodeForPackage(GameWindow.class).getBoolean(SOUND_PREFERENCE, true);
        } catch (RuntimeException exception) {
            return true;
        }
    }

    private static void saveSoundPreference(boolean on) {
        try {
            Preferences.userNodeForPackage(GameWindow.class).putBoolean(SOUND_PREFERENCE, on);
        } catch (RuntimeException ignored) {
            // 저장하지 못해도 이번 실행에서는 그대로 쓴다.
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
        private Alert startDialog;
        private final GameAudio audio;
        private final Button soundToggle = new Button();
        private boolean soundOn;

        View(GameSession session, ImageCatalog images, GameAudio audio, boolean soundOn) {
            this.session = session;
            this.audio = audio;
            this.soundOn = soundOn;
            Runnable leave = () -> requestLeave(() -> { });
            screens.put(ScreenState.CONNECT, new ConnectPane(session, images));
            screens.put(ScreenState.LOBBY, new LobbyPane(session, images, leave));
            screens.put(ScreenState.MAP, new MapPane(session, images, leave));
            screens.put(ScreenState.EVENT, new TeamVotePane(session, images, leave));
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
            // 효과음 단추는 채팅 줄 오른쪽 끝에 둔다. 어느 화면에서나 같은 자리에 있다.
            soundToggle.getStyleClass().add("sound-toggle");
            soundToggle.setTooltip(new Tooltip("효과음 켜기·끄기 (Ctrl+M)"));
            soundToggle.setOnAction(event -> toggleSound());
            showSound();
            HBox.setHgrow(chat.bar(), Priority.ALWAYS);
            HBox bottom = new HBox(chat.bar(), soundToggle);
            // 접속 화면에서는 채팅 줄이 빠져도 단추는 오른쪽 끝에 남는다. 높이도 채팅 줄과 같게 둔다.
            bottom.setAlignment(Pos.CENTER_RIGHT);
            bottom.setMinHeight(ChatPane.BAR_HEIGHT);
            bottom.setPrefHeight(ChatPane.BAR_HEIGHT);
            bottom.setMaxHeight(ChatPane.BAR_HEIGHT);
            bottom.setPadding(new Insets(0, 12, 0, 0));
            bottom.getStyleClass().add("chat-bar");
            frame.setBottom(bottom);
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

            // 012: 방장 시작 단추는 확인 창을 거친다.
            ((LobbyPane) screens.get(ScreenState.LOBBY)).onStart(this::requestStart);
            session.onChange(this::refresh);
            if (soundOn) audio.prepare();
            refresh();
        }

        /** 효과음을 켜거나 끈다. 켤 때는 켜졌음을 짧게 들려준다. */
        void toggleSound() {
            soundOn = !soundOn;
            saveSoundPreference(soundOn);
            showSound();
            if (soundOn) audio.play(SoundCue.TAP);
            else audio.stopAll();
        }

        private void showSound() {
            soundToggle.setText(soundOn ? "효과음 켬" : "효과음 끔");
            soundToggle.setAccessibleText(soundOn ? "효과음 켜짐. 누르면 끕니다" : "효과음 꺼짐. 누르면 켭니다");
        }

        Parent root() {
            return root;
        }

        static void addStyles(List<String> stylesheets) {
            GameFonts.load();
            for (String file : List.of("game.css", "cards.css", "workshop.css", "results.css")) {
                String path = "/window/" + file;
                stylesheets.add(Objects.requireNonNull(GameWindow.class.getResource(path), path).toExternalForm());
            }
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

        /**
         * 방장 시작 확인 창 (012). 예를 고르고 그때도 시작할 수 있을 때만 START를 보낸다. 기본 단추는 아니요라서
         * Enter·Esc·창 닫기는 아무것도 보내지 않는다. 열려 있는 동안 조건이 깨지면 refresh가 창을 닫는다.
         */
        void requestStart() {
            if (!session.canStart() || startDialog != null) {
                return;
            }
            ButtonType yes = new ButtonType(StartConfirm.YES, ButtonBar.ButtonData.OK_DONE);
            ButtonType no = new ButtonType(StartConfirm.NO, ButtonBar.ButtonData.CANCEL_CLOSE);
            Alert dialog = new Alert(Alert.AlertType.CONFIRMATION, StartConfirm.DETAIL, yes, no);
            dialog.setTitle(StartConfirm.TITLE);
            Label question = new Label(StartConfirm.QUESTION);
            question.setWrapText(true);
            question.setMinHeight(Region.USE_PREF_SIZE);
            question.setMaxWidth(Double.MAX_VALUE);
            question.setPadding(new Insets(18, 22, 12, 22));
            question.setStyle("-fx-font-size: 18px; -fx-font-weight: normal;");
            dialog.getDialogPane().setHeader(question);
            Label detail = new Label(StartConfirm.DETAIL);
            detail.setWrapText(true);
            detail.setMinHeight(Region.USE_PREF_SIZE);
            detail.setPrefWidth(490);
            detail.setPadding(new Insets(4, 22, 18, 22));
            detail.setMaxWidth(Double.MAX_VALUE);
            detail.getStyleClass().add("content");
            dialog.getDialogPane().setContent(detail);
            dialog.getDialogPane().setPrefWidth(540);
            dialog.setResizable(true);
            if (root.getScene() != null && root.getScene().getWindow() != null) {
                dialog.initOwner(root.getScene().getWindow());
                dialog.initModality(Modality.WINDOW_MODAL);
            }
            addStyles(dialog.getDialogPane().getStylesheets());
            dialog.getDialogPane().getStyleClass().add("leave-dialog");
            Button yesButton = (Button) dialog.getDialogPane().lookupButton(yes);
            Button noButton = (Button) dialog.getDialogPane().lookupButton(no);
            yesButton.setDefaultButton(false);
            yesButton.getStyleClass().add("primary-button");
            noButton.setDefaultButton(true);

            startDialog = dialog;
            dialog.setOnShown(event -> noButton.requestFocus());
            dialog.setOnHidden(event -> {
                startDialog = null;
                StartConfirm.decide(session, dialog.getResult() == yes);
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
            board.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("lobby-reception"),
                    current == ScreenState.LOBBY);
            board.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("map-storybook"),
                    current == ScreenState.MAP);
            Screen screen = screens.get(current);
            // 마지막 한 방의 다가가기가 끝날 때까지만 전투 화면을 그대로 둔다. 상태·소리·알림은 그대로 처리한다.
            boolean finishingBlow = current != shown && holdsFinishingBlow(current);
            if (current != shown && !finishingBlow) {
                screenArea.getChildren().setAll(screen.node());
                shown = current;
            }
            if (!finishingBlow) screen.refresh();
            chat.refresh();
            // 꺼져 있어도 꺼내 버려, 다시 켰을 때 지난 소리가 몰려 나오지 않게 한다.
            for (SoundCue cue : session.takeSounds()) {
                if (soundOn) audio.play(cue);
            }
            showNotice(session.notice().orElse(null));
            if (leaveDialog != null && current != leaveScreen) {
                // 결과는 취소 버튼으로 정해진다. hidden 처리에서 화면이 바뀐 것을 보고 나가지 않는다.
                leaveDialog.close();
            }
            if (startDialog != null && !session.canStart()) {
                // 방장이 바뀌었거나 누가 준비를 풀거나 들어오고 나가면 확인 창을 닫는다. 결과는 아니요가 된다.
                startDialog.close();
            }
        }

        /**
         * 전투에서 보상·지도·결과로 넘어갈 때 공격자가 아직 돌아오는 중이면 true. 돌아오면 다시 그린다.
         * 나가기·끊김(접속·대기 화면)은 기다리지 않고 바로 넘어가며, 그때 움직임은 멈춘다.
         */
        private boolean holdsFinishingBlow(ScreenState next) {
            return shown == ScreenState.BATTLE
                    && (next == ScreenState.CHOICE || next == ScreenState.MAP
                        || next == ScreenState.EVENT || next == ScreenState.RESULT)
                    && screens.get(ScreenState.BATTLE) instanceof BattlePane battle
                    && battle.runAfterApproaches(this::refresh);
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
