package chiikawa.client.window;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.Protocol;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.util.Duration;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 접속 화면 (contracts/screens.md 1번). 입력값은 접속 화면으로 돌아와도 남는다.
 * 연결은 GameSession → Outbox가 보내기 스레드에서 하므로 버튼을 눌러도 창이 멈추지 않는다.
 */
final class ConnectPane implements GameWindow.Screen {
    private static final int MAX_NICKNAME = 12;

    private final GameSession session;
    private final TextField host = new TextField("localhost");
    private final TextField port = new TextField(String.valueOf(Protocol.DEFAULT_PORT));
    private final TextField nickname = new TextField();
    private final Button connect = new Button("접속");
    private final StackPane root;

    ConnectPane(GameSession session, ImageCatalog images) {
        this.session = session;

        Label title = new Label("먼작귀 토벌대");
        title.getStyleClass().add("screen-title");
        Label subtitle = new Label("1~3명이 함께 큰 괴물을 물리치는 협동 카드 게임");
        subtitle.getStyleClass().add("subtitle");

        HBox characters = new HBox(16);
        characters.setAlignment(Pos.CENTER);
        for (Character character : Character.values()) {
            characters.getChildren().add(images.character(character, 96));
        }

        host.setPromptText("서버 주소");
        port.setPromptText("포트");
        nickname.setPromptText("1~12자");
        // 12자를 넘게 쓸 수 없게만 한다. 어떤 글자를 쓸 수 있는지는 서버가 판단한다.
        nickname.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().length() <= MAX_NICKNAME ? change : null));

        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(10);
        form.addRow(0, new Label("서버 주소"), host);
        form.addRow(1, new Label("포트"), port);
        form.addRow(2, new Label("닉네임"), nickname);
        host.setPrefWidth(260);

        connect.setDefaultButton(true); // 닉네임을 쓰고 Enter로 접속
        connect.setMaxWidth(Double.MAX_VALUE);
        connect.getStyleClass().add("primary-button");
        connect.setOnAction(event -> session.connect(host.getText(), port.getText(), nickname.getText()));

        Label addressHelp = new Label("다른 컴퓨터의 서버면 서버 창에 보이는 주소를 넣으세요.\n"
                + "주소와 포트는 각각 입력하세요. 이 컴퓨터의 서버는 localhost입니다.");
        addressHelp.setWrapText(true);
        addressHelp.setMaxWidth(396);
        addressHelp.getStyleClass().add("subtitle");

        VBox card = new VBox(18, title, subtitle, characters, form, addressHelp, connect);
        card.setAlignment(Pos.CENTER);
        card.getStyleClass().add("panel");
        card.setMaxWidth(460);
        card.setMaxHeight(VBox.USE_PREF_SIZE);

        root = new StackPane(card);
        var countdown = new Timeline(new KeyFrame(Duration.millis(250), event -> refreshButton()));
        countdown.setCycleCount(Timeline.INDEFINITE);
        root.sceneProperty().addListener((observable, before, after) -> {
            if (after == null) countdown.stop(); else countdown.play();
        });
        host.textProperty().addListener(observable -> refreshButton());
        port.textProperty().addListener(observable -> refreshButton());
        nickname.textProperty().addListener(observable -> refreshButton());
        var background = images.image("backgrounds/connect-wide-v2.png")
                .or(() -> images.image("backgrounds/connect-v1.png"))
                .or(() -> images.image("backgrounds/connect-v1.jpg"));
        if (background.isPresent()) {
            var picture = new javafx.scene.image.ImageView(background.get());
            picture.setPreserveRatio(true);
            picture.setSmooth(true);
            picture.setMouseTransparent(true);
            picture.setManaged(false);
            root.getChildren().addFirst(picture);
            root.setStyle("-fx-background-color: #fff9ef;");
            card.setStyle("-fx-background-color: rgba(255, 250, 242, 0.90);"
                    + "-fx-background-radius: 22; -fx-border-radius: 22;"
                    + "-fx-border-color: rgba(164, 125, 89, 0.25);");
            Runnable fit = () -> {
                double scale = Math.max(root.getWidth() / background.get().getWidth(),
                        root.getHeight() / background.get().getHeight());
                picture.setFitWidth(background.get().getWidth() * scale);
                picture.setLayoutX((root.getWidth() - background.get().getWidth() * scale) / 2);
                picture.setLayoutY((root.getHeight() - background.get().getHeight() * scale) / 2);
            };
            root.widthProperty().addListener(observable -> fit.run());
            root.heightProperty().addListener(observable -> fit.run());
            var clip = new javafx.scene.shape.Rectangle();
            clip.widthProperty().bind(root.widthProperty());
            clip.heightProperty().bind(root.heightProperty());
            root.setClip(clip);
        }
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void refresh() {
        boolean waiting = session.connecting();
        connect.setDisable(waiting);
        refreshButton();
        host.setDisable(waiting);
        port.setDisable(waiting);
        nickname.setDisable(waiting);
    }

    private void refreshButton() {
        long seconds = session.resumeSeconds(host.getText(), port.getText(), nickname.getText());
        connect.setText(session.connecting() ? "접속 중…" :
                seconds > 0 ? "이전 게임 재접속 · " + seconds + "초" : "접속");
    }
}
