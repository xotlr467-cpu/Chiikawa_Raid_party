package chiikawa.client.window;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.PlayerEntry;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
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
    private final Label playersTitle = new Label();
    private final VBox playerRows = new VBox(8);
    private final Button ready = new Button("준비");
    private final Button unready = new Button("준비 취소");
    private final Button start = new Button("시작");
    private Runnable requestStart = () -> { };
    private final BorderPane root = new BorderPane();

    LobbyPane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;

        Label title = new Label("로비");
        title.getStyleClass().add("screen-title");
        Label hint = new Label("캐릭터를 고르고 준비를 누르세요. 모두 준비하면 방장이 시작을 눌러 출발합니다.");
        hint.getStyleClass().add("subtitle");
        VBox header = new VBox(4, title, hint);

        HBox characterRow = new HBox(20);
        characterRow.setAlignment(Pos.CENTER);
        characterRow.setFillHeight(false);
        for (Character character : Character.values()) {
            characterRow.getChildren().add(characterCard(character, images));
        }

        playersTitle.getStyleClass().add("section-title");
        VBox playersPanel = new VBox(12, playersTitle, playerRows);
        playersPanel.getStyleClass().add("panel");
        playersPanel.setPrefWidth(320);
        playersPanel.setMinWidth(320);

        ready.getStyleClass().add("primary-button");
        ready.setOnAction(event -> session.ready());
        unready.setOnAction(event -> session.unready());
        // 012: 방장에게만 보이고, 누르면 확인 창을 거친다. 모두 준비하기 전에는 누를 수 없다.
        start.getStyleClass().add("primary-button");
        start.setOnAction(event -> requestStart.run());
        Button leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        leave.setOnAction(event -> requestLeave.run());
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox buttons = new HBox(12, leave, gap, unready, ready, start);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        root.setTop(header);
        root.setCenter(characterRow);
        root.setRight(playersPanel);
        root.setBottom(buttons);
        BorderPane.setMargin(playersPanel, new Insets(0, 0, 0, 24));
        BorderPane.setMargin(buttons, new Insets(24, 0, 0, 0));
        root.setPadding(new Insets(32));
        root.sceneProperty().addListener((observable, oldScene, scene) -> {
            if (scene == null) {
                readyOwners.clear();
                sprites.values().forEach(CharacterSprite::idle);
            }
        });
    }

    /** 012: 시작 단추를 누르면 부를 확인 창 열기. 창(View)이 연결한다. */
    void onStart(Runnable requestStart) {
        this.requestStart = java.util.Objects.requireNonNull(requestStart);
    }

    private Button characterCard(Character character, ImageCatalog images) {
        Label name = new Label(character.displayName());
        name.getStyleClass().add("card-name");
        Label role = new Label(character.role() + " · HP " + character.maxHp());
        Label picked = new Label();
        picked.getStyleClass().add("picked-by");
        // 12자 닉네임도 잘리지 않게 줄을 바꾼다(SC-006).
        picked.setWrapText(true);
        picked.setMaxWidth(190);
        picked.setPrefWidth(190);
        picked.setMinHeight(44); // 두 줄 높이
        picked.setAlignment(Pos.TOP_CENTER);
        pickedBy.put(character, picked);

        var sprite = images.sprite(character, 160);
        sprites.put(character, sprite);
        VBox content = new VBox(10, sprite, name, role, picked);
        content.setAlignment(Pos.CENTER);

        Button card = new Button(character.displayName());
        card.setGraphic(content);
        card.setContentDisplay(ContentDisplay.GRAPHIC_ONLY); // 글자는 화면 읽기 도구용으로만 둔다
        card.getStyleClass().add("character-card");
        // 고른 사람 이름 길이와 상관없이 세 카드 크기를 같게 둔다.
        card.setMinSize(230, 340);
        card.setPrefSize(230, 340);
        card.setMaxSize(230, 340);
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
            if (owner.isEmpty()) {
                picked.setText("비어 있음");
            } else if (owner.get().nickname().equals(myName)) {
                picked.setText("내 캐릭터");
                card.getStyleClass().add("character-card-mine");
            } else {
                picked.setText("선택: " + owner.get().nickname());
                card.getStyleClass().add("character-card-taken");
            }
        }

        playersTitle.setText("참가자 (" + players.size() + "/" + MAX_PLAYERS + ")");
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
        Label name = new Label(order + ". " + player.nickname() + (leader ? " (방장)" : "") + (mine ? " (나)" : ""));
        name.getStyleClass().add("player-name");
        name.setMinWidth(Region.USE_PREF_SIZE);
        Label character = new Label(player.character() == null ? "고르는 중" : player.character().displayName());
        Label state = new Label(player.ready() ? "준비 완료" : "준비 중");
        state.getStyleClass().add(player.ready() ? "state-ready" : "state-waiting");
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox details = new HBox(8, character, gap, state);
        VBox row = new VBox(2, name, details);
        row.getStyleClass().add("player-row");
        return row;
    }
}
