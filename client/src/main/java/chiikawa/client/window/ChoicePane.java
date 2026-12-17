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
            case UPGRADE -> "카드 한 장을 강화하세요 (최대 +2)";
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
            // 툴팁·낭독에 쓰는 원문. 화면에서는 아래처럼 나누어 보여도 이 글은 그대로 둔다.
            String bodyText = ChoiceText.body(card, upgrade);
            var description = upgrade ? upgradeComparison(card) : wrapped(new Label(bodyText), 210, "choice-card-text");
            var price = session.run().priceOf(option.id());
            // 게임 글꼴에서 · 가 공백으로 보여 번호는 작은 둥근 배지로 이름과 떼어 둔다.
            // 이름과 기력·가격은 다른 줄에 두어 긴 이름이나 가격이 말줄임으로 잘리지 않게 한다.
            var name = wrapped(new Label(card.displayName()), 150, "choice-card-title");
            var nameRow = new HBox(6);
            nameRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            String number = chiikawa.client.CardLabels.number(option.id());
            if (!number.isEmpty()) {
                var badge = new Label(number);
                badge.getStyleClass().add("choice-card-number");
                badge.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                nameRow.getChildren().add(badge);
            }
            nameRow.getChildren().add(name);
            var meta = wrapped(new Label(ChoiceText.meta(card, price)), 210, "choice-card-text");
            // 등급은 그림 왼쪽 위에 겹쳐 보인다. 이름 줄(번호·강화 단계)과 겹치지 않는다.
            var rarity = new Label(card.rarity().displayName());
            rarity.getStyleClass().addAll("card-rarity", card.rarity().styleClass());
            rarity.setMouseTransparent(true);
            var picture = new javafx.scene.layout.StackPane(images.card(card.kind(), 190, upgrade ? 90 : 110), rarity);
            javafx.scene.layout.StackPane.setAlignment(rarity, javafx.geometry.Pos.TOP_LEFT);
            javafx.scene.layout.StackPane.setMargin(rarity, new Insets(4));
            var content = new VBox(6, picture, nameRow, meta, description);
            var button = new Button();
            button.getStyleClass().add("choice-card");
            if (card.rarity().special()) button.getStyleClass().add("choice-card-" + card.rarity().styleClass());
            button.setGraphic(content);
            // 폭 240은 그대로. 강화 비교는 두 칸(지금/다음)이 들어가도록 조금 더 높게 둔다.
            double height = upgrade ? 340 : 290;
            button.setPrefSize(240, height);
            button.setMinSize(240, height);
            button.setMaxSize(240, height);
            String tip = ChoiceText.title(option.id(), card) + " · " + card.rarity().displayName()
                    + " · " + ChoiceText.meta(card, price) + "\n" + bodyText;
            button.setTooltip(new Tooltip(tip));
            button.setAccessibleText(action + " " + tip.replace('\n', ' '));
            button.setDisable(!session.canChoose() || !session.canAfford(option.id()));
            button.setOnAction(event -> session.choose(option.id()));
            cards.getChildren().add(button);
        }
        skip.setDisable(!session.canChoose());
    }

    /** 줄바꿈을 허용하고 필요한 만큼 높이를 차지하는 글 칸. */
    private static Label wrapped(Label label, double maxWidth, String styleClass) {
        label.setWrapText(true);
        label.setMaxWidth(maxWidth);
        label.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        label.getStyleClass().add(styleClass);
        return label;
    }

    /**
     * 강화 비교: 지금 효과는 차분한 갈색 글, 다음 효과는 연한 녹색 둥근 바탕의 진한 초록 글로 따로 둔다.
     * 문구는 ChoiceText.upgrade와 같은 형식이다. 최대 단계면 지금 칸만 보인다.
     */
    private static VBox upgradeComparison(chiikawa.common.model.CardRef card) {
        var now = wrapped(new Label("지금 " + card.levelLabel() + ": " + ChoiceText.plain(card.description())),
                210, "choice-upgrade-now");
        var box = new VBox(4, now);
        if (card.canUpgrade()) {
            var next = card.upgrade();
            box.getChildren().add(wrapped(new Label("다음 " + next.levelLabel() + ": " + ChoiceText.plain(next.description())),
                    210, "choice-upgrade-next"));
        }
        return box;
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
            var item = new MenuItem(ChoiceText.removeItem(card.id(), card.card()));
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
