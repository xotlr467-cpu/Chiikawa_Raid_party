package chiikawa.client.window;

import chiikawa.client.DeckText;
import chiikawa.common.protocol.ShopActions;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.RunEntries.ChoiceKind;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;

/** Private reward/upgrade options, followed by the server's waiting list. */
final class ChoicePane extends BorderPane implements GameWindow.Screen {
    private final GameSession session;
    private final ImageCatalog images;
    private final Label title = new Label();
    private final Label status = new Label();
    private final RunClock clock;
    private final RewardBoard reward;
    private final HBox choiceHeader;
    private final ScrollPane choiceScroll;
    private final HBox choiceFooter;
    private final FlowPane services = new FlowPane(10, 8);
    private final FlowPane cards = new FlowPane(14, 14);
    private final Button skip = new Button("건너뛰기");
    private final Button deck = new Button("내 덱 보기");
    private Dialog<Void> deckDialog;
    private ListView<String> deckCards;

    ChoicePane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session; this.images = images;
        clock = new RunClock(session);
        reward = new RewardBoard(session, images, requestLeave, this::showDeck);
        setPadding(new Insets(24));
        title.getStyleClass().add("screen-title");
        status.setWrapText(true);
        status.getStyleClass().add("status-line");
        choiceHeader = new HBox(20, new VBox(8, title, status, clock));
        cards.setPadding(new Insets(8, 4, 8, 4));
        choiceScroll = new ScrollPane(new VBox(10, services, cards));
        choiceScroll.getStyleClass().add("choice-scroll");
        choiceScroll.setFitToWidth(true);
        BorderPane.setMargin(choiceScroll, new Insets(20, 0, 20, 0));
        skip.setOnAction(event -> session.skip());
        var leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        leave.setOnAction(event -> requestLeave.run());
        deck.setOnAction(event -> showDeck());
        choiceFooter = new HBox(16, deck, skip, leave);
        sceneProperty().addListener((observable, before, after) -> {
            if (after == null && deckDialog != null) deckDialog.close();
        });
    }

    @Override public Node node() { return this; }

    @Override public void refresh() {
        refreshDeck();
        boolean rewarding = session.run().phase().orElse(null) == RunPhase.REWARD;
        if (rewarding) {
            if (getCenter() != reward) {
                setPadding(Insets.EMPTY);
                setTop(null);
                setBottom(null);
                setCenter(reward);
            }
            reward.refresh();
            return;
        }
        if (getCenter() != choiceScroll) {
            setPadding(new Insets(24));
            setTop(choiceHeader);
            setCenter(choiceScroll);
            setBottom(choiceFooter);
        }
        var kind = session.run().choiceKind()
                .orElse(session.run().phase().orElse(null) == RunPhase.SHOP ? ChoiceKind.SHOP : ChoiceKind.REWARD);
        boolean upgrade = kind == ChoiceKind.UPGRADE;
        boolean shop = kind == ChoiceKind.SHOP;
        String action = switch (kind) {
            case REWARD -> "보상";
            case UPGRADE -> "강화";
            case REMOVE -> "제거";
            case SHOP -> "구매";
        };
        String balance = session.run().gold().map(gold -> " · 내 골드 " + gold).orElse("");
        title.setText(switch (kind) {
            case REWARD -> "전투 보상 · 카드 한 장을 고르세요";
            case UPGRADE -> "카드 한 장을 강화하세요 (최대 v3)";
            case REMOVE -> "덱에서 제거할 카드 한 장을 고르세요";
            case SHOP -> "상점" + balance;
        });
        skip.setText(shop ? "그냥 지나가기" : "건너뛰기");
        status.setText(session.waitingForOthers() ? "다른 사람을 기다리는 중 · 남은 사람: " + String.join(", ", session.run().waiting())
                : session.choicePending() ? "선택 요청을 확인하는 중입니다"
                : session.run().choiceKind().isEmpty() ? "선택지를 받는 중입니다"
                : session.run().choices().isEmpty() ? "고를 카드가 없습니다. " + skip.getText() + "를 눌러주세요"
                : kind == ChoiceKind.REMOVE ? "고른 카드는 이번 판의 덱에서 빠집니다"
                : shop ? "상품 하나만 고를 수 있어요. 카드 새로고침은 구매 전에 한 번 가능합니다."
                : "카드를 고르거나 건너뛸 수 있습니다");
        clock.refresh();
        services.getChildren().clear();
        services.setManaged(shop && !session.waitingForOthers());
        services.setVisible(services.isManaged());
        if (services.isManaged()) showServices();
        cards.getChildren().clear();
        for (var option : session.run().choices()) {
            var card = option.card();
            var description = new Label(upgrade ? "v" + card.level() + " " + card.description()
                    + "\n→ v" + (card.level() + 1) + " " + card.upgrade().description() : card.description());
            description.setText(description.getText().replace('×', 'x').replace("→ ", "다음 "));
            description.setWrapText(true);
            description.setMaxWidth(210);
            String price = session.run().priceOf(option.id()).map(value -> " · " + value + "골드").orElse("");
            var name = new Label(option.id() + " · " + card.displayName() + " · 기력 " + card.cost() + price);
            name.setWrapText(true);
            name.getStyleClass().add("choice-card-title");
            description.getStyleClass().add("choice-card-text");
            // 등급은 그림 왼쪽 위에 겹쳐 보인다. 이름 줄(번호·v표기·기력)과 겹치지 않는다.
            var rarity = new Label(card.rarity().displayName());
            rarity.getStyleClass().addAll("card-rarity", card.rarity().styleClass());
            rarity.setMouseTransparent(true);
            var picture = new javafx.scene.layout.StackPane(images.card(card.kind(), 190, 110), rarity);
            javafx.scene.layout.StackPane.setAlignment(rarity, javafx.geometry.Pos.TOP_LEFT);
            javafx.scene.layout.StackPane.setMargin(rarity, new Insets(4));
            var content = new VBox(10, picture, name, description);
            var button = new Button();
            button.getStyleClass().add("choice-card");
            if (card.rarity().special()) button.getStyleClass().add("choice-card-" + card.rarity().styleClass());
            button.setGraphic(content);
            button.setPrefSize(240, 270);
            button.setMinSize(240, 270);
            button.setMaxSize(240, 270);
            button.setAccessibleText(action + " " + option.id() + " " + card.displayName() + " "
                    + card.rarity().displayName() + price + " " + description.getText());
            button.setDisable(!session.canChoose() || !session.canAfford(option.id()));
            button.setOnAction(event -> session.choose(option.id()));
            cards.getChildren().add(button);
        }
        skip.setDisable(!session.canChoose());
    }

    private Button service(String title, int price, String option) {
        var button = new Button(title + " · " + price + "골드");
        button.setDisable(!session.canChoose() || session.run().gold().orElse(0) < price);
        button.setOnAction(event -> session.choose(option));
        services.getChildren().add(button);
        return button;
    }

    private void showServices() {
        var run = session.run();
        if (!run.shopRefreshed()) service("카드 새로고침", ShopActions.REFRESH_PRICE, ShopActions.REFRESH);
        var own = run.party().orElse(java.util.List.of()).stream()
                .filter(member -> member.nickname().equals(session.room().nickname())).findFirst();
        var hp = own.map(member -> "HP " + member.hp() + "/" + member.maxHp()).orElse("HP");
        var heal = service(hp + " · " + ShopActions.HEAL_PERCENT + "% 회복", ShopActions.HEAL_PRICE, ShopActions.HEAL);
        if (own.map(member -> member.hp() == 0 || member.hp() == member.maxHp()).orElse(false)) heal.setDisable(true);
        var remove = new MenuButton("카드 제거 · " + ShopActions.REMOVE_PRICE + "골드");
        remove.setDisable(!session.canChoose() || run.gold().orElse(0) < ShopActions.REMOVE_PRICE
                || run.deck().size() <= ShopActions.MIN_DECK_SIZE);
        for (var card : run.deck()) {
            var item = new MenuItem(card.id() + " · " + card.card().displayName() + " · " + card.card().description());
            item.setOnAction(event -> session.choose(ShopActions.remove(card.id())));
            remove.getItems().add(item);
        }
        services.getChildren().add(remove);
        run.shopRelic().ifPresent(relic -> {
            var button = service("팀 유물 · " + relic.title(), ShopActions.RELIC_PRICE, ShopActions.RELIC);
            button.setTooltip(new Tooltip(relic.description()));
            button.setAccessibleHelp(relic.description());
        });
    }

    private void showDeck() {
        if (deckDialog != null || getScene() == null) return;
        deckCards = new ListView<>();
        deckCards.setPrefSize(570, 310);
        deckCards.setAccessibleText("내 덱 카드 목록");
        deckDialog = new Dialog<>();
        deckDialog.initOwner(getScene().getWindow());
        deckDialog.setTitle("내 덱 보기");
        var pane = deckDialog.getDialogPane();
        GameWindow.View.addStyles(pane.getStylesheets());
        pane.getStyleClass().add("leave-dialog");
        pane.setContent(deckCards);
        pane.getButtonTypes().add(ButtonType.CLOSE);
        ((Button) pane.lookupButton(ButtonType.CLOSE)).setText("닫기");
        deckDialog.setOnHidden(event -> {
            deckDialog = null;
            deckCards = null;
        });
        refreshDeck();
        deckDialog.show();
    }

    private void refreshDeck() {
        var cards = session.run().deck();
        deck.setDisable(cards.isEmpty());
        if (deckDialog == null) return;
        deckDialog.setHeaderText("내 덱 · " + cards.size() + "장");
        var rows = DeckText.rows(cards);
        if (!deckCards.getItems().equals(rows)) deckCards.getItems().setAll(rows);
    }
}
