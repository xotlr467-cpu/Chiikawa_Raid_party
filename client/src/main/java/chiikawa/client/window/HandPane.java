package chiikawa.client.window;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.layout.StackPane;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Hand and ally selection. Only GameSession decides what requests to send. */
public final class HandPane extends VBox {
    static final double CARD_WIDTH = 160;
    static final double CARD_HEIGHT = 252;
    static final double PICTURE_HEIGHT = 120;
    /** 다시 그린 뒤 초점을 돌려줄 때 쓰는 userData 앞머리. */
    static final String CARD_KEY = "card:";
    static final String TARGET_BUTTON_KEY = "target-button:";
    static final String CANCEL_KEY = "target-cancel";

    private final GameSession session;
    private final ImageCatalog images;
    private final HBox cards = new HBox(10);
    private final HBox targets = new HBox(8);
    private final EnergyMeter energyMeter = new EnergyMeter();

    public HandPane(GameSession session, ImageCatalog images) {
        super(4);
        this.session = session;
        this.images = images;
        setPadding(new Insets(2, 8, 2, 8));
        cards.setAlignment(Pos.CENTER_LEFT);
        cards.setPadding(new Insets(4));
        var scroll = new ScrollPane(cards);
        scroll.setFitToHeight(true);
        scroll.setFitToWidth(true);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportHeight(CARD_HEIGHT + 12);
        scroll.setMinHeight(CARD_HEIGHT + 22);
        scroll.getStyleClass().add("hand-scroll");
        targets.setAlignment(Pos.CENTER);
        var energyArea = new StackPane(energyMeter);
        energyArea.setMinWidth(112); energyArea.setPrefWidth(112); energyArea.setMaxWidth(112);
        energyArea.setAlignment(Pos.CENTER);
        var row = new HBox(14, energyArea, scroll);
        row.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(scroll, javafx.scene.layout.Priority.ALWAYS);
        getChildren().addAll(targets, row);
    }

    public void refresh() {
        int energy = session.battle().players().stream()
                .filter(player -> player.nickname().equals(session.battle().nickname()))
                .mapToInt(player -> player.energy()).findFirst().orElse(0);
        energyMeter.setEnergy(energy);
        cards.getChildren().clear();
        String picking = session.targetSelection().map(TargetSelection::cardId).orElse(null);
        String picked = null;
        for (var card : session.battle().hand()) {
            var choice = CardChoice.from(card, session.battle());
            var cost = new Label(String.valueOf(choice.cost()));
            cost.getStyleClass().add("hand-card-cost");
            boolean maxLevel = choice.card().level() == chiikawa.common.model.CardRef.MAX_LEVEL;
            var title = new Label(maxLevel ? choice.kind().displayName() : choice.name());
            title.getStyleClass().add("hand-card-title");
            title.setMaxWidth(CARD_WIDTH - 84);
            title.setMinWidth(0);
            title.setWrapText(true);
            title.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            var top = new StackPane(title, cost);
            top.setPrefWidth(CARD_WIDTH - 20);
            top.setMinHeight(44);
            StackPane.setAlignment(cost, Pos.CENTER_LEFT);
            var badgeText = choice.damageBadge();
            var art = images.card(choice.kind(), CARD_WIDTH - 20, badgeText.isPresent() ? 80 : PICTURE_HEIGHT);
            var picture = new StackPane(art);
            if (badgeText.isPresent()) StackPane.setAlignment(art, Pos.TOP_CENTER);
            picture.setMinHeight(PICTURE_HEIGHT);
            picture.getStyleClass().add("hand-card-picture");
            if (maxLevel) {
                var level = new Label("v3");
                level.getStyleClass().add("hand-card-level");
                StackPane.setAlignment(level, Pos.TOP_RIGHT);
                StackPane.setMargin(level, new Insets(5));
                picture.getChildren().add(level);
            }
            // 등급은 왼쪽 위: 오른쪽 위 v3, 아래쪽 예상 피해와 겹치지 않는다.
            choice.rarityBadge().ifPresent(text -> {
                var rarity = new Label(text);
                rarity.getStyleClass().addAll("card-rarity", choice.rarity().styleClass());
                rarity.setMouseTransparent(true);
                StackPane.setAlignment(rarity, Pos.TOP_LEFT);
                StackPane.setMargin(rarity, new Insets(5));
                picture.getChildren().add(rarity);
            });
            // 번들 글꼴에서 곱셈 기호가 공백으로 표시되어 화면에는 x를 쓴다.
            badgeText.ifPresent(badge -> {
                var amount = new Label(badge.replace('×', 'x'));
                amount.getStyleClass().add("hand-card-preview-amount");
                var note = new Label(choice.damageNote());
                note.getStyleClass().add("hand-card-preview-note");
                var preview = new VBox(0, amount, note);
                preview.setAlignment(Pos.CENTER);
                preview.setMaxSize(javafx.scene.layout.Region.USE_PREF_SIZE, javafx.scene.layout.Region.USE_PREF_SIZE);
                preview.setMouseTransparent(true);
                preview.getStyleClass().add("hand-card-preview");
                if (choice.buff() > 0) preview.getStyleClass().add("hand-card-preview-buffed");
                StackPane.setAlignment(preview, Pos.BOTTOM_CENTER);
                StackPane.setMargin(preview, new Insets(0, 4, 4, 4));
                picture.getChildren().add(preview);
            });
            var description = new Label(choice.description().replace('×', 'x'));
            description.getStyleClass().add("hand-card-text");
            if (choice.rarity().special()) {
                description.setStyle("-fx-font-size: 15px;");
                description.setText(description.getText().replaceFirst(", ", "\n").replace("자신 ", "").replace("아군 전원 ", "전체 "));
            }
            description.setWrapText(true);
            description.setMaxWidth(CARD_WIDTH - 20);
            description.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            description.setAlignment(Pos.CENTER);
            description.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
            description.setPrefWidth(CARD_WIDTH - 20);
            var content = new VBox(5, top, picture, description);
            content.setAlignment(Pos.TOP_CENTER);
            var button = new Button();
            button.setGraphic(content);
            button.getStyleClass().add("hand-card");
            if (choice.upgraded()) button.getStyleClass().add("hand-card-upgraded");
            if (choice.rarity().special()) button.getStyleClass().add("hand-card-" + choice.rarity().styleClass());
            var detailText = choice.damageDetail();
            button.setAccessibleText(choice.id() + " " + choice.name()
                    + choice.rarityBadge().map(text -> " " + text).orElse("")
                    + " 기력 " + choice.cost() + " " + choice.description()
                    + detailText.map(detail -> " " + detail).orElse(""));
            detailText.ifPresent(detail -> button.setTooltip(
                    new javafx.scene.control.Tooltip(choice.name() + " · " + choice.description().replace('×', 'x') + "\n" + detail)));
            button.setMinSize(CARD_WIDTH, CARD_HEIGHT);
            button.setPrefSize(CARD_WIDTH, CARD_HEIGHT);
            button.setMaxSize(CARD_WIDTH, CARD_HEIGHT);
            button.setDisable(!choice.usable());
            if (choice.dimmed()) {
                button.getStyleClass().add("hand-card-dimmed");
                picture.setOpacity(0.5);
            }
            button.setUserData(CARD_KEY + choice.id());
            if (choice.id().equals(picking)) {
                // 대상을 고르는 중인 카드. 다시 누르면 고르기를 새로 연다(서버로 보내지 않는다).
                button.getStyleClass().add("hand-card-selected");
                picked = choice.name() + " " + choice.description();
            }
            button.setOnAction(event -> session.playCard(choice.id()));
            cards.getChildren().add(button);
        }
        if (cards.getChildren().isEmpty()) cards.getChildren().add(new Label("손패가 없습니다"));
        targets.getChildren().clear();
        String effect = picked;
        session.targetSelection().ifPresent(selection -> {
            // 그림을 누르는 것이 기본이고, 아래 버튼과 숫자키·Esc는 키보드용 대신 길이다.
            var prompt = new Label((effect == null ? "" : "‘" + effect + "’ ") + "대상: 아군 그림을 누르세요 · 숫자키 · Esc 취소");
            prompt.getStyleClass().add("target-prompt");
            targets.getChildren().add(prompt);
            int order = 0;
            for (var player : session.battle().players()) {
                order += 1;
                String nickname = player.nickname();
                boolean eligible = selection.candidates().contains(nickname);
                var button = new Button("P" + order + " " + nickname
                        + (eligible ? " · HP " + player.hp() + "/" + player.maxHp() : " · 선택 불가"));
                button.getStyleClass().add(eligible ? "target-button" : "target-button-off");
                button.setUserData(TARGET_BUTTON_KEY + nickname);
                button.setDisable(!eligible);
                button.setOnAction(event -> {
                    // 다시 그려 떨어진 버튼이나 지난 고르기에서 만든 버튼은 보내지 않는다.
                    if (button.getScene() != null && session.targetSelection().map(selection::equals).orElse(false)) {
                        session.chooseTarget(nickname);
                    }
                });
                targets.getChildren().add(button);
            }
            var cancel = new Button("취소");
            cancel.setUserData(CANCEL_KEY);
            cancel.setOnAction(event -> session.cancelTarget());
            targets.getChildren().add(cancel);
        });
        targets.setVisible(!targets.getChildren().isEmpty());
        targets.setManaged(targets.isVisible());
    }
}
