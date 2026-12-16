package chiikawa.client.window;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.model.Difficulty;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 로비 화면 (contracts/screens.md 2번). RoomView 값만 그리고, 누르면 요청만 보낸다.
 * 다른 사람이 고른 캐릭터나 준비 중 캐릭터 바꾸기도 요청은 보내고 서버 거절로 알린다.
 */
final class LobbyPane implements GameWindow.Screen {
    private static final int MAX_PLAYERS = 3;

    private final GameSession session;
    private final Map<Character, Button> cards = new EnumMap<>(Character.class);
    private final Map<Character, Label> pickedBy = new EnumMap<>(Character.class);
    private final Map<Character, CharacterSprite> sprites = new EnumMap<>(Character.class);
    private final Map<Character, String> readyOwners = new EnumMap<>(Character.class);
    private final Map<Difficulty, Button> levels = new EnumMap<>(Difficulty.class);
    private final Label playersTitle = new Label();
    private final VBox playerRows = new VBox(8);
    private final Button ready = new Button("준비");
    private final Button unready = new Button("준비 취소");
    private final Button start = new Button("토벌 출발!");
    private Runnable requestStart = () -> { };
    private final javafx.scene.layout.StackPane root = new javafx.scene.layout.StackPane();

    LobbyPane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;

        root.getStyleClass().add("reception-lobby");
        var background = images.image("images/lobby_background.png");
        double width = background.map(javafx.scene.image.Image::getWidth).orElse(1672.0);
        double height = background.map(javafx.scene.image.Image::getHeight).orElse(941.0);
        var board = new javafx.scene.layout.Pane();
        board.setMinSize(width, height);
        board.setPrefSize(width, height);
        board.setMaxSize(width, height);
        background.ifPresent(image -> {
            var picture = new javafx.scene.image.ImageView(image);
            picture.setMouseTransparent(true);
            board.getChildren().add(picture);
        });
        int index = 0;
        for (Character character : Character.values()) {
            var card = characterCard(character, images);
            place(board, card, width, height, 0.165 + index++ * 0.164, 0.443, 0.138, 0.300);
        }
        playersTitle.getStyleClass().add("reception-count");
        place(board, playersTitle, width, height, 0.768, 0.382, 0.187, 0.040);
        playerRows.setSpacing(0);
        place(board, playerRows, width, height, 0.765, 0.420, 0.192, 0.204);

        ready.getStyleClass().add("primary-button");
        ready.getStyleClass().add("reception-ready");
        ready.setOnAction(event -> session.ready());
        unready.setOnAction(event -> session.unready());
        unready.getStyleClass().add("reception-ready");
        // 012: 방장에게만 보이고, 누르면 확인 창을 거친다. 모두 준비하기 전에는 누를 수 없다.
        start.getStyleClass().add("primary-button");
        start.getStyleClass().add("reception-start");
        start.setOnAction(event -> requestStart.run());
        Button leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        leave.getStyleClass().add("reception-leave");
        leave.setOnAction(event -> requestLeave.run());
        place(board, leave, width, height, 0.035, 0.914, 0.105, 0.055);
        place(board, ready, width, height, 0.317, 0.883, 0.134, 0.060);
        place(board, unready, width, height, 0.317, 0.883, 0.134, 0.060);
        place(board, start, width, height, 0.466, 0.883, 0.156, 0.060);
        HBox selector = new HBox(8);
        selector.setAlignment(Pos.CENTER);
        Label label = new Label("난이도 · 적 HP");
        label.setStyle("-fx-font-size: 20px; -fx-text-fill: #563d37;");
        selector.setStyle("-fx-background-color: #fff8eb; -fx-background-radius: 20;");
        selector.getChildren().add(label);
        for (Difficulty level : Difficulty.values()) {
            Button button = new Button(level.displayName() + " " + level.hpPercent() + "%");
            button.setOnAction(event -> session.changeDifficulty(level));
            levels.put(level, button);
            selector.getChildren().add(button);
        }
        place(board, selector, width, height, 0.156, 0.773, 0.495, 0.077);
        var scale = new javafx.scene.transform.Scale(1, 1, 0, 0);
        board.getTransforms().add(scale);
        root.getChildren().add(new javafx.scene.Group(board));
        root.setMinSize(0, 0);
        Runnable fit = () -> {
            double factor = Math.max(root.getWidth() / width, root.getHeight() / height);
            scale.setX(factor); scale.setY(factor);
        };
        root.widthProperty().addListener(observable -> fit.run());
        root.heightProperty().addListener(observable -> fit.run());
        var clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(root.widthProperty());
        clip.heightProperty().bind(root.heightProperty());
        root.setClip(clip);
        root.sceneProperty().addListener((observable, oldScene, scene) -> {
            if (scene == null) {
                readyOwners.clear();
                sprites.values().forEach(CharacterSprite::idle);
            }
        });
    }

    /** All anchors use fractions of the actual artwork, including the background itself. */
    private static void place(javafx.scene.layout.Pane board, Region node, double width, double height,
                              double x, double y, double w, double h) {
        node.setManaged(false);
        node.setMinSize(width * w, height * h);
        node.setPrefSize(width * w, height * h);
        node.setMaxSize(width * w, height * h);
        node.resizeRelocate(width * x, height * y, width * w, height * h);
        board.getChildren().add(node);
    }

    /** 012: 시작 단추를 누르면 부를 확인 창 열기. 창(View)이 연결한다. */
    void onStart(Runnable requestStart) {
        this.requestStart = java.util.Objects.requireNonNull(requestStart);
    }

    private Button characterCard(Character character, ImageCatalog images) {
        Label name = new Label(character.displayName());
        name.getStyleClass().add("card-name");
        Label role = new Label(character.role() + " · HP " + character.maxHp() + "\n" + switch (character) {
            case CHIIKAWA -> "HP 절반 이하일 때\n라운드 시작 보호막 +3";
            case HACHIWARE -> "매 전투 첫 차례에\n기력 +1";
            case USAGI -> "내 차례 세 번째 공격\n타격당 피해 +3";
        });
        role.getStyleClass().add("reception-card-role");
        Label picked = new Label();
        picked.getStyleClass().add("picked-by");
        // 12자 닉네임도 잘리지 않게 줄을 바꾼다(SC-006).
        picked.setWrapText(true);
        picked.setMaxWidth(210);
        picked.setPrefWidth(210);
        picked.setMinHeight(56); // 긴 선택자 이름도 두 줄로 표시
        picked.setAlignment(Pos.TOP_CENTER);
        pickedBy.put(character, picked);

        var sprite = images.sprite(character, 92);
        sprites.put(character, sprite);
        VBox content = new VBox(2, sprite, name, role, picked);
        role.setStyle("-fx-font-size: 18px; -fx-text-alignment: center;");
        role.setMinHeight(Region.USE_PREF_SIZE);
        role.setMaxWidth(215);
        role.setAlignment(Pos.CENTER);
        content.setAlignment(Pos.CENTER);

        Button card = new Button(character.displayName());
        card.setGraphic(content);
        card.setTooltip(new javafx.scene.control.Tooltip(character.passive()));
        card.setContentDisplay(ContentDisplay.GRAPHIC_ONLY); // 글자는 화면 읽기 도구용으로만 둔다
        card.getStyleClass().add("character-card");
        // 고른 사람 이름 길이와 상관없이 세 카드 크기를 같게 둔다.
        card.setMinSize(0, 0);
        card.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        card.setOnAction(event -> session.select(character));
        cards.put(character, card);
        return card;
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void refresh() {
        levels.forEach((level, button) -> {
            boolean chosen = level == session.room().difficulty();
            button.setDisable(chosen || !session.room().canChangeDifficulty());
            button.setStyle("-fx-font-size: 19px; -fx-padding: 8 12; -fx-opacity: 1;"
                    + (chosen ? "-fx-background-color: #865043; -fx-text-fill: white;" : ""));
        });
        List<PlayerEntry> players = session.room().players();
        Optional<PlayerEntry> me = session.me();
        String myName = session.room().nickname();

        for (Character character : Character.values()) {
            Optional<PlayerEntry> owner = players.stream().filter(p -> p.character() == character).findFirst();
            Button card = cards.get(character);
            String readyOwner = owner.filter(PlayerEntry::ready).map(PlayerEntry::nickname).orElse(null);
            if (readyOwner != null && !readyOwner.equals(readyOwners.get(character))) {
                sprites.get(character).play(CharacterMotion.VICTORY);
            } else if (readyOwner == null && readyOwners.containsKey(character)) {
                sprites.get(character).idle();
            }
            if (readyOwner == null) readyOwners.remove(character);
            else readyOwners.put(character, readyOwner);
            card.getStyleClass().removeAll("character-card-mine", "character-card-taken");
            Label picked = pickedBy.get(character);
            picked.getStyleClass().remove("selection-stamp");
            picked.setGraphic(null);
            if (owner.isEmpty()) {
                picked.setText("비어 있음");
            } else if (owner.get().nickname().equals(myName)) {
                picked.setText("선택 완료");
                var check = new Label("✓");
                check.getStyleClass().add("selection-check");
                picked.setGraphic(check);
                picked.getStyleClass().add("selection-stamp");
                card.getStyleClass().add("character-card-mine");
            } else {
                picked.setText(owner.get().nickname() + "님 선택");
                card.getStyleClass().add("character-card-taken");
            }
        }

        playersTitle.setText("참가자 " + players.size() + " / " + MAX_PLAYERS);
        playerRows.getChildren().clear();
        for (int i = 0; i < players.size(); i++) {
            playerRows.getChildren().add(playerRow(i + 1, players.get(i), players.get(i).nickname().equals(myName)));
        }

        boolean isReady = me.map(PlayerEntry::ready).orElse(false);
        // 내 준비 상태에 따라 버튼 하나만 보인다.
        ready.setVisible(!isReady);
        ready.setManaged(!isReady);
        unready.setVisible(isReady);
        unready.setManaged(isReady);
        boolean leader = session.showsStart();
        start.setVisible(leader);
        start.setManaged(leader);
        start.setDisable(!session.canStart());
    }

    private Node playerRow(int order, PlayerEntry player, boolean mine) {
        boolean leader = player.nickname().equals(session.room().leader());
        Label name = new Label(order + ". " + player.nickname());
        name.getStyleClass().add("player-name");
        name.setMinWidth(0);
        name.setWrapText(true);
        name.setMaxWidth(310);
        name.setMinHeight(Region.USE_PREF_SIZE);
        Label character = new Label((leader ? "방장 · " : "")
                + (player.character() == null ? "고르는 중" : player.character().displayName()) + (mine ? " · 나" : ""));
        character.setStyle("-fx-font-size: 18px;");
        name.setStyle("-fx-font-size: 20px;");
        Label state = new Label(player.ready() ? "준비 완료" : "준비 중");
        state.getStyleClass().add(player.ready() ? "state-ready" : "state-waiting");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox details = new HBox(8, character, gap, state);
        VBox row = new VBox(2, name, details);
        row.getStyleClass().add("player-row");
        row.setMinHeight(63);
        row.setPrefHeight(63);
        row.setMaxHeight(63);
        return row;
    }
}
