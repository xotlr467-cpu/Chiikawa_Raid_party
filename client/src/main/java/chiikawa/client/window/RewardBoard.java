package chiikawa.client.window;

import chiikawa.client.BattleView;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import java.util.List;
import javafx.animation.FadeTransition;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Polygon;
import javafx.util.Duration;

/** The reward counter only displays choices and sends the existing session actions. */
final class RewardBoard extends Pane {
    private static final double CARD_WIDTH = 190;
    private static final double CARD_HEIGHT = 245;
    private static final PseudoClass URGENT = PseudoClass.getPseudoClass("urgent");
    private static final PseudoClass PICKED = PseudoClass.getPseudoClass("picked");
    private final GameSession session;
    private final ImageCatalog images;
    private final ImageView background = new ImageView();
    private final VBox heading;
    private final RunClock clock;
    private final Label status = new Label();
    private final HBox cards = new HBox(18);
    private final StackPane portrait = new StackPane();
    private final Button deck = new Button("내 덱 보기");
    private final Button skip = new Button("건너뛰기");
    private final Button leave = new Button("나가기");
    private final HBox actions = new HBox(14, deck, skip);
    private List<ChoiceOption> shown = List.of();
    private BattleView shownBattle;
    private Button selected;

    RewardBoard(GameSession session, ImageCatalog images, Runnable requestLeave, Runnable showDeck) {
        this.session = session;
        this.images = images;
        getStyleClass().add("reward-board");
        background.setPreserveRatio(true);
        background.setMouseTransparent(true);
        var title = new Label("토벌 완료!");
        title.getStyleClass().add("reward-title");
        var subtitle = new Label("보상 카드 한 장을 골라주세요.");
        subtitle.getStyleClass().add("reward-subtitle");
        heading = new VBox(2, title, subtitle);
        heading.setAlignment(Pos.CENTER);
        clock = new RunClock(session);
        clock.getStyleClass().add("reward-clock");
        clock.textProperty().addListener(observable -> updateUrgency());
        status.getStyleClass().add("reward-status");
        status.setWrapText(true);
        status.setAlignment(Pos.CENTER);
        status.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        cards.setAlignment(Pos.CENTER);
        deck.setOnAction(event -> showDeck.run());
        skip.setOnAction(event -> session.skip());
        leave.setOnAction(event -> requestLeave.run());
        leave.getStyleClass().add("leave-button");
        List.of(deck, skip, leave).forEach(button -> button.getStyleClass().add("reward-action"));
        getChildren().addAll(background, heading, clock, cards, portrait, status, actions, leave);
        getChildren().forEach(node -> node.setManaged(false));
        sceneProperty().addListener((observable, previous, scene) -> {
            if (scene == null) reset();
        });
    }

    void refresh() {
        if (background.getImage() == null) {
            images.image("backgrounds/reward_background.png").ifPresent(background::setImage);
        }
        if (shownBattle != session.battle()) {
            reset();
            shownBattle = session.battle();
            session.me().ifPresent(player -> {
                if (player.character() == null) return;
                var sprite = images.sprite(player.character(), 175);
                portrait.getChildren().setAll(sprite);
                sprite.play(CharacterMotion.VICTORY);
            });
        }
        var options = session.run().choices();
        boolean waiting = session.waitingForOthers();
        if (!waiting && !options.equals(shown)) {
            shown = List.copyOf(options);
            selected = null;
            cards.getChildren().clear();
            for (var option : shown) {
                var button = card(option);
                cards.getChildren().add(button);
                reveal(button, cards.getChildren().size() - 1);
            }
        }
        boolean canChoose = session.canChoose();
        if (canChoose && selected != null) {
            selected.pseudoClassStateChanged(PICKED, false);
            selected = null;
        }
        if (waiting && selected != null) selected.pseudoClassStateChanged(PICKED, true);
        cards.getChildren().forEach(node -> node.setDisable(!canChoose));
        skip.setDisable(!canChoose);
        deck.setDisable(session.run().deck().isEmpty());
        status.setText(waiting ? "다른 참가자의 선택을 기다리는 중 · " + String.join(", ", session.run().waiting())
                : session.choicePending() ? "선택을 확인하는 중입니다"
                : session.run().choiceKind().isEmpty() ? "보상 카드를 받는 중입니다"
                : options.isEmpty() ? "고를 카드가 없습니다. 건너뛰기를 눌러주세요." : "");
        status.setVisible(!status.getText().isEmpty());
        clock.refresh();
        updateUrgency();
        requestLayout();
    }

    private Button card(ChoiceOption option) {
        var card = option.card();
        var title = new Label(card.kind().displayName());
        title.getStyleClass().add("hand-card-title");
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        title.setMaxWidth(CARD_WIDTH - 85);
        title.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        var bolt = new Polygon(7, 0, 1, 9, 5, 9, 3, 17, 12, 6, 8, 6);
        bolt.getStyleClass().add("energy-bolt-on");
        var cost = new HBox(3, bolt, new Label(Integer.toString(card.cost())));
        cost.getStyleClass().add("reward-cost");
        cost.setAlignment(Pos.CENTER_LEFT);
        var top = new StackPane(title, cost);
        top.setMinHeight(45);
        top.setPrefWidth(CARD_WIDTH - 20);
        StackPane.setAlignment(cost, Pos.CENTER_LEFT);
        cost.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        var picture = new StackPane(images.card(card.kind(), CARD_WIDTH - 22, 125));
        picture.getStyleClass().add("hand-card-picture");
        picture.setMinHeight(125);
        ChoiceText.badge(card).ifPresent(text -> {
            var level = new Label(text);
            level.getStyleClass().add("hand-card-level");
            if (!card.canUpgrade()) level.getStyleClass().add("hand-card-level-max");
            level.setMouseTransparent(true);
            StackPane.setAlignment(level, Pos.TOP_RIGHT);
            StackPane.setMargin(level, new javafx.geometry.Insets(5));
            picture.getChildren().add(level);
        });
        var detail = new Label(ChoiceText.plain(card.description()));
        detail.getStyleClass().add("hand-card-text");
        detail.setWrapText(true);
        detail.setAlignment(Pos.CENTER);
        detail.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        detail.setPrefWidth(CARD_WIDTH - 20);
        detail.setMaxWidth(CARD_WIDTH - 20);
        var content = new VBox(5, top, picture, detail);
        content.setAlignment(Pos.TOP_CENTER);
        var button = new Button();
        button.getStyleClass().addAll("hand-card", "reward-card", switch (card.effects().getFirst().kind()) {
            case DAMAGE -> "reward-attack";
            case SHIELD -> "reward-defense";
            default -> "reward-support";
        });
        button.setGraphic(content);
        button.setMinSize(CARD_WIDTH, CARD_HEIGHT);
        button.setPrefSize(CARD_WIDTH, CARD_HEIGHT);
        button.setMaxSize(CARD_WIDTH, CARD_HEIGHT);
        String spoken = chiikawa.client.CardLabels.number(option.id()) + " · " + ChoiceText.nameWithLevel(card)
                + " · 기력 " + card.cost() + " · " + ChoiceText.plain(card.description());
        button.setAccessibleText(spoken);
        button.setTooltip(new javafx.scene.control.Tooltip(spoken));
        button.setOnAction(event -> {
            if (!session.canChoose()) return;
            selected = button;
            session.choose(option.id());
        });
        return button;
    }

    private void reveal(Button button, int index) {
        button.setOpacity(0.55);
        var fade = new FadeTransition(Duration.millis(150), button);
        fade.setToValue(1);
        fade.setDelay(Duration.millis(index * 55L));
        fade.play();
    }

    private void updateUrgency() {
        clock.pseudoClassStateChanged(URGENT, session.run().timeLeftMs() <= 8_000);
    }

    private void reset() {
        portrait.getChildren().clear();
        cards.getChildren().clear();
        shownBattle = null;
        shown = List.of();
        selected = null;
    }

    @Override protected void layoutChildren() {
        background.setFitWidth(getWidth());
        background.setFitHeight(getHeight());
        double width = background.getImage() == null ? getWidth() : background.getLayoutBounds().getWidth();
        double height = background.getImage() == null ? getHeight() : background.getLayoutBounds().getHeight();
        double x = (getWidth() - width) / 2;
        double y = (getHeight() - height) / 2;
        background.relocate(x, y);
        place(heading, x + width * .50, y + height * .15);
        place(clock, x + width * .75, y + height * .15);
        place(cards, x + width * .50, y + height * .50);
        place(portrait, x + width * .16, y + height * .69);
        status.setPrefWidth(width * .60);
        place(status, x + width * .50, y + height * .74);
        place(actions, x + width * .50, y + height * .89);
        place(leave, x + width * .15, y + height * .89);
    }

    private static void place(Region region, double centerX, double centerY) {
        region.autosize();
        region.relocate(centerX - region.getWidth() / 2, centerY - region.getHeight() / 2);
    }
}
