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
    private static final javafx.css.PseudoClass PICKED = javafx.css.PseudoClass.getPseudoClass("picked");
    private static final javafx.css.PseudoClass WAITING = javafx.css.PseudoClass.getPseudoClass("waiting");
    private static final javafx.scene.layout.BackgroundSize COVER = new javafx.scene.layout.BackgroundSize(
            javafx.scene.layout.BackgroundSize.AUTO, javafx.scene.layout.BackgroundSize.AUTO, true, true, false, true);
    // 강화 공방 전용 머리: 왼쪽 제목 판, 오른쪽 안내·타이머 판. 가운데는 비워 모루 그림이 보이게 한다.
    private final VBox plainHeading = new VBox(8);
    private final Label workshopName = new Label("강화 공방");
    private final VBox plaque = new VBox(4);
    private final VBox guide = new VBox(6);
    private final VBox workshopTop;
    private boolean workshop;
    /** 내가 방금 고른 카드. 다시 고를 수 있게 되면 지운다. */
    private String picked;

    ChoicePane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session; this.images = images;
        clock = new RunClock(session);
        reward = new RewardBoard(session, images, requestLeave, this::showDeck);
        setPadding(new Insets(24));
        title.getStyleClass().add("screen-title");
        status.setWrapText(true);
        status.getStyleClass().add("status-line");
        plainHeading.getChildren().addAll(title, status, clock);
        choiceHeader = new HBox(20, plainHeading);
        workshopName.getStyleClass().add("workshop-name");
        workshopName.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        plaque.getStyleClass().add("workshop-plaque");
        plaque.setMaxWidth(330);
        plaque.setPrefWidth(300);
        plaque.setMinWidth(260);
        guide.setMinWidth(240);
        plaque.setAccessibleText("강화 공방");
        guide.getStyleClass().add("workshop-guide");
        guide.setMaxWidth(330);
        guide.setPrefWidth(300);
        guide.setAlignment(javafx.geometry.Pos.TOP_RIGHT);
        var gap = new javafx.scene.layout.Region();
        HBox.setHgrow(gap, javafx.scene.layout.Priority.ALWAYS);
        gap.setMinWidth(120);
        var headerRow = new HBox(12, plaque, gap, guide);
        headerRow.setAlignment(javafx.geometry.Pos.TOP_LEFT);
        // 창이 클수록 카드 줄을 조금 더 내려 모루 빛이 보이게 한다. 작은 창에서도 첫 줄의 카드는 한 번에 보이도록 한다.
        var anvilGap = new javafx.scene.layout.Region();
        anvilGap.setMinHeight(0);
        anvilGap.prefHeightProperty().bind(javafx.beans.binding.Bindings.max(0,
                javafx.beans.binding.Bindings.min(116, heightProperty().subtract(520).multiply(0.7))));
        workshopTop = new VBox(headerRow, anvilGap);
        workshopTop.getStyleClass().add("workshop-top");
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
        choiceFooter.getStyleClass().add("choice-footer");
        sceneProperty().addListener((observable, before, after) -> {
            if (after == null && deckDialog != null) deckDialog.close();
        });
    }

    @Override public Node node() { return this; }

    @Override public void refresh() {
        refreshDeck();
        boolean rewarding = session.run().phase().orElse(null) == RunPhase.REWARD;
        if (rewarding) {
            setWorkshop(false);
            if (getCenter() != reward) {
                setPadding(Insets.EMPTY);
                setTop(null);
                setBottom(null);
                setCenter(reward);
            }
            reward.refresh();
            return;
        }
        var kind = session.run().choiceKind()
                .orElse(session.run().phase().orElse(null) == RunPhase.SHOP ? ChoiceKind.SHOP : ChoiceKind.REWARD);
        boolean upgrade = kind == ChoiceKind.UPGRADE;
        boolean shop = kind == ChoiceKind.SHOP;
        if (getCenter() != choiceScroll) {
            setPadding(new Insets(24));
            setTop(workshop ? workshopTop : choiceHeader);
            setCenter(choiceScroll);
            setBottom(choiceFooter);
        }
        setWorkshop(upgrade);
        if (session.canChoose()) picked = null;
        boolean waiting = session.waitingForOthers() || session.choicePending();
        guide.pseudoClassStateChanged(WAITING, waiting);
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
            // 기력은 그림 오른쪽 위 둥근 배지로 보이므로 글 줄에는 가격만 둔다(가격이 없으면 줄을 없앤다).
            var content = new VBox(6);
            // 등급은 그림 왼쪽 위에 겹쳐 보인다. 이름 줄(번호·강화 단계)과 겹치지 않는다.
            var rarity = new Label(card.rarity().displayName());
            rarity.getStyleClass().addAll("card-rarity", card.rarity().styleClass());
            rarity.setMouseTransparent(true);
            var energy = WorkshopCards.energyBadge(card.cost());
            var art = images.card(card.kind(), 190, upgrade ? 84 : 110);
            var picture = new javafx.scene.layout.StackPane(art, rarity, energy);
            picture.getStyleClass().add("workshop-art");
            javafx.scene.layout.StackPane.setAlignment(rarity, javafx.geometry.Pos.TOP_LEFT);
            javafx.scene.layout.StackPane.setMargin(rarity, new Insets(4));
            javafx.scene.layout.StackPane.setAlignment(energy, javafx.geometry.Pos.TOP_RIGHT);
            javafx.scene.layout.StackPane.setMargin(energy, new Insets(3));
            boolean mine = option.id().equals(picked);
            if (mine) {
                var ribbon = new Label(upgrade ? "강화 선택" : "선택함");
                ribbon.getStyleClass().add("workshop-picked-ribbon");
                ribbon.setMouseTransparent(true);
                javafx.scene.layout.StackPane.setAlignment(ribbon, javafx.geometry.Pos.BOTTOM_CENTER);
                javafx.scene.layout.StackPane.setMargin(ribbon, new Insets(0, 0, 4, 0));
                picture.getChildren().add(ribbon);
            }
            content.getChildren().addAll(picture, nameRow);
            price.ifPresent(value -> content.getChildren().add(
                    wrapped(new Label(value + "골드"), 210, "workshop-price")));
            content.getChildren().add(description);
            var button = new Button();
            button.getStyleClass().addAll("choice-card", WorkshopCards.FRAME, WorkshopCards.frameClass(card.rarity()));
            if (card.rarity().special()) button.getStyleClass().add("choice-card-" + card.rarity().styleClass());
            button.pseudoClassStateChanged(PICKED, mine);
            button.setGraphic(content);
            // 폭 240은 그대로. 강화 비교는 두 칸(지금/다음)이 들어가도록 조금 더 높게 둔다.
            double height = upgrade ? 288 : 252;
            button.setPrefSize(240, height);
            button.setMinSize(240, height);
            button.setMaxSize(240, height);
            String tip = ChoiceText.title(option.id(), card) + " · " + card.rarity().displayName()
                    + " · " + ChoiceText.meta(card, price) + "\n" + bodyText;
            button.setTooltip(new Tooltip(tip));
            button.setAccessibleText(action + " " + tip.replace('\n', ' '));
            button.setDisable(!session.canChoose() || !session.canAfford(option.id()));
            button.setOnAction(event -> {
                picked = option.id();
                session.choose(option.id());
            });
            cards.getChildren().add(button);
        }
        skip.setDisable(!session.canChoose());
    }

    /**
     * 강화 단계에서만 공방 그림을 화면 전체에 cover로 깔고, 머리를 제목 판·안내 판으로 바꾼다.
     * 그림이 없으면 workshop.css가 정한 바탕색만 보인다. 상점·제거는 카드 틀만 같고 배경은 그대로다.
     */
    private void setWorkshop(boolean on) {
        if (workshop == on) return;
        workshop = on;
        if (on) {
            getStyleClass().add(WorkshopCards.SCREEN);
            plaque.getChildren().setAll(workshopName, title);
            guide.getChildren().setAll(status, clock);
            cards.setAlignment(javafx.geometry.Pos.TOP_CENTER);
            choiceFooter.setAlignment(javafx.geometry.Pos.CENTER);
            // 작성자 CSS가 코드 배경을 덮으므로 workshop.css는 이 화면 바탕을 건드리지 않는다. 그림이 없을 때의 색도 여기서 준다.
            var fill = new javafx.scene.layout.BackgroundFill(javafx.scene.paint.Color.web("#4a3424"), null, null);
            var art = images.image(WorkshopCards.BACKGROUND).map(image -> new javafx.scene.layout.BackgroundImage(image,
                    javafx.scene.layout.BackgroundRepeat.NO_REPEAT, javafx.scene.layout.BackgroundRepeat.NO_REPEAT,
                    javafx.scene.layout.BackgroundPosition.CENTER, COVER)).stream().toList();
            setBackground(new javafx.scene.layout.Background(java.util.List.of(fill), art));
        } else {
            getStyleClass().remove(WorkshopCards.SCREEN);
            plainHeading.getChildren().setAll(title, status, clock);
            cards.setAlignment(javafx.geometry.Pos.TOP_LEFT);
            choiceFooter.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            setBackground(null);
        }
        // 제목 판이 좁아 긴 안내가 말줄임 없이 두 줄로 내려가게 한다.
        title.setWrapText(on);
        title.setMinHeight(on ? javafx.scene.layout.Region.USE_PREF_SIZE : javafx.scene.layout.Region.USE_COMPUTED_SIZE);
        if (getTop() != null) setTop(on ? workshopTop : choiceHeader);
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
     * 강화 비교: "지금"은 크림색 종이 칸, "다음"은 청록 테두리 칸에 두고 사이에 CSS 도형 화살표를 둔다.
     * 단계 꼬리표와 효과를 다른 줄에 두어 긴 효과가 잘리지 않게 한다. 최대 단계면 지금 칸과 안내만 보인다.
     * 낭독·툴팁 문구는 ChoiceText.upgrade 그대로다.
     */
    private static VBox upgradeComparison(chiikawa.common.model.CardRef card) {
        var box = new VBox(3, comparisonRow("지금", card, "workshop-now"));
        box.getStyleClass().add("workshop-compare");
        if (card.canUpgrade()) {
            var arrow = new javafx.scene.layout.Region();
            arrow.getStyleClass().add("workshop-arrow");
            var arrowRow = new HBox(arrow);
            arrowRow.setAlignment(javafx.geometry.Pos.CENTER);
            box.getChildren().addAll(arrowRow, comparisonRow("다음", card.upgrade(), "workshop-next"));
        } else {
            box.getChildren().add(wrapped(new Label("이미 최대 강화입니다"), 210, "workshop-maxed"));
        }
        return box;
    }

    private static VBox comparisonRow(String when, chiikawa.common.model.CardRef card, String styleClass) {
        var tag = new Label(when + " " + card.levelLabel());
        tag.getStyleClass().add("workshop-tag");
        tag.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        var text = wrapped(new Label(ChoiceText.plain(card.description())), 200, "workshop-effect");
        var row = new VBox(2, tag, text);
        row.getStyleClass().add(styleClass);
        row.setMaxWidth(212);
        return row;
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
