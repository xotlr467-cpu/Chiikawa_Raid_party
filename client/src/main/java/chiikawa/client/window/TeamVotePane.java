package chiikawa.client.window;

import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.TeamVoteKind;
import chiikawa.common.protocol.RunEntries.MemberState;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javafx.animation.FadeTransition;
import javafx.beans.binding.Bindings;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundImage;
import javafx.scene.layout.BackgroundPosition;
import javafx.scene.layout.BackgroundRepeat;
import javafx.scene.layout.BackgroundSize;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

/**
 * 팀 투표 화면. 고를 수 있는 선택지와 투표 결과는 서버가 정한다.
 * 장면 그림을 화면 가득 깔고, 가운데 그림을 가리지 않도록 위에는 작은 제목·묘사·타이머만,
 * 아래에는 선택지 카드와 파티·나가기만 둔다. 1100x590 창에서도 잘리지 않는 높이를 지킨다.
 */
final class TeamVotePane extends StackPane implements GameWindow.Screen {
    private static final PseudoClass URGENT = PseudoClass.getPseudoClass("urgent");
    private static final PseudoClass RESOLVED = PseudoClass.getPseudoClass("resolved");
    private static final BackgroundSize COVER =
            new BackgroundSize(BackgroundSize.AUTO, BackgroundSize.AUTO, true, true, false, true);
    private static final List<TeamOffer> RELIC_TILES = List.of(TeamOffer.RELIC_HERB_POUCH, TeamOffer.RELIC_BELL,
            TeamOffer.RELIC_HERB_MAP, TeamOffer.RELIC_WHETSTONE, TeamOffer.RELIC_DETOUR,
            TeamOffer.RELIC_TENT, TeamOffer.RELIC_BANNER, TeamOffer.RELIC_ACORN);
    private final GameSession session;
    private final ImageCatalog images;
    private final RunClock clock;
    /** 장면 그림. 스타일 클래스가 없어 CSS가 배경을 덮지 않는다. */
    private final Region backdrop = new Region();
    private final HBox party = new HBox(8);
    private final Map<TeamOffer, Label> descriptions = new EnumMap<>(TeamOffer.class);
    private final Map<TeamOffer, Button> buttons = new EnumMap<>(TeamOffer.class);
    private final Map<TeamOffer, Label> voters = new EnumMap<>(TeamOffer.class);
    private final Label title = new Label();
    private final Label sceneLine = new Label();
    private final Label instruction = new Label();
    private final Label locked = new Label();
    private final HBox offers = new HBox(28);
    private TeamVoteKind shown;
    private List<TeamOffer> shownOffers = List.of();

    TeamVotePane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;
        this.images = images;
        clock = new RunClock(session);
        getStyleClass().add("event-scene");
        backdrop.setMouseTransparent(true);
        var scrim = new Region();
        scrim.getStyleClass().add("event-scrim");
        scrim.setMouseTransparent(true);

        title.getStyleClass().add("event-title");
        sceneLine.getStyleClass().add("event-scene-line");
        clock.getStyleClass().add("event-clock");
        instruction.getStyleClass().add("event-instruction");
        instruction.managedProperty().bind(instruction.textProperty().isNotEmpty());
        instruction.visibleProperty().bind(instruction.managedProperty());
        var status = new HBox(8, clock, instruction);
        status.setAlignment(Pos.CENTER);
        var header = new VBox(5, title, sceneLine, status);
        header.setAlignment(Pos.TOP_CENTER);
        header.setPickOnBounds(false);

        offers.setAlignment(Pos.BOTTOM_CENTER);
        offers.setPickOnBounds(false);
        // 넓은 창에서는 카드를 좌우로 벌려 가운데 그림이 보이게 한다.
        offers.spacingProperty().bind(Bindings.createDoubleBinding(
                () -> Math.max(24, Math.min(260, getWidth() * 0.16)), widthProperty()));
        for (TeamOffer offer : TeamOffer.values()) makeOffer(offer);
        locked.getStyleClass().add("event-locked");
        locked.setWrapText(true);
        locked.setTextAlignment(TextAlignment.CENTER);
        locked.setMaxWidth(760);
        var lockedRow = new HBox(locked);
        lockedRow.setAlignment(Pos.CENTER);
        lockedRow.setPickOnBounds(false);
        lockedRow.managedProperty().bind(locked.textProperty().isNotEmpty());
        lockedRow.visibleProperty().bind(lockedRow.managedProperty());

        party.setAlignment(Pos.CENTER_LEFT);
        var leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        leave.setOnAction(event -> requestLeave.run());
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var footer = new HBox(10, party, spacer, leave);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setPickOnBounds(false);
        var bottom = new VBox(8, offers, lockedRow, footer);
        bottom.setAlignment(Pos.BOTTOM_CENTER);
        bottom.setPickOnBounds(false);

        var layout = new BorderPane();
        layout.setTop(header);
        layout.setBottom(bottom);
        layout.setPadding(new Insets(14, 22, 14, 22));
        layout.setPickOnBounds(false);
        getChildren().setAll(backdrop, scrim, layout);

        clock.textProperty().addListener(observable ->
                clock.pseudoClassStateChanged(URGENT, session.run().timeLeftMs() <= 8_000));
        sceneProperty().addListener((observable, previous, scene) -> {
            if (scene == null) shown = null;
        });
    }

    private void makeOffer(TeamOffer offer) {
        var name = new Label(offer.title());
        name.getStyleClass().add("event-offer-title");
        var description = new Label(offer.description());
        description.getStyleClass().add("event-offer-text");
        descriptions.put(offer, description);
        var voteList = new Label();
        voteList.getStyleClass().add("event-offer-voters");
        var button = new Button();
        button.getStyleClass().add("event-offer");
        double width = offer.isRelic() ? 270 : 318;
        double height = offer.isRelic() ? 218 : 120;
        for (Label label : List.of(name, description, voteList)) {
            label.setMaxWidth(width - 28);
            label.setAlignment(Pos.CENTER);
            label.setTextAlignment(TextAlignment.CENTER);
        }
        description.setWrapText(true);
        description.setMinHeight(38);
        var panel = new VBox(4, name, description, voteList);
        panel.setAlignment(Pos.TOP_CENTER);
        if (offer.isRelic()) {
            // 기존 유물 그림: 묶음 그림의 칸을 쓰고, 칸이 없는 유물은 낱장 그림을 쓴다.
            int tile = RELIC_TILES.indexOf(offer);
            boolean shield = offer == TeamOffer.RELIC_SHIELD || offer == TeamOffer.RELIC_BANNER;
            var artwork = new ImageView();
            String file = shield ? "relic_wooden_shield.png" : "relic_campfire.png";
            images.image("backgrounds/" + (tile < 0 ? file : "relics.png")).ifPresent(image -> {
                artwork.setImage(image);
                if (tile >= 0) {
                    double w = image.getWidth() / 4, h = image.getHeight() / 2;
                    artwork.setViewport(new javafx.geometry.Rectangle2D(tile % 4 * w, tile / 4 * h, w, h));
                }
            });
            artwork.setPreserveRatio(true);
            artwork.setFitWidth(84);
            artwork.setFitHeight(84);
            var picture = new StackPane(artwork);
            picture.setMinSize(96, 88);
            picture.setMaxSize(96, 88);
            picture.getStyleClass().add("event-relic-picture");
            panel.getChildren().addFirst(picture);
            button.getStyleClass().add("event-offer-relic");
        }
        button.setGraphic(panel);
        button.setMinSize(width, height);
        button.setPrefSize(width, height);
        button.setMaxSize(width, height);
        button.setOnAction(event -> session.vote(offer.name()));
        buttons.put(offer, button);
        voters.put(offer, voteList);
    }

    @Override public Node node() { return this; }

    @Override public void refresh() {
        clock.refresh();
        var run = session.run();
        TeamVoteKind kind = run.teamVoteKind();
        List<TeamOffer> current = offersOf(kind, run.options());
        if (shown != kind || !current.equals(shownOffers)) {
            boolean kindChanged = shown != kind;
            shown = kind;
            shownOffers = current;
            offers.getChildren().setAll(current.stream().map(buttons::get).toList());
            for (int i = 0; i < current.size(); i++) {
                var classes = buttons.get(current.get(i)).getStyleClass();
                classes.removeAll("event-offer-first", "event-offer-second");
                classes.add(i == 0 ? "event-offer-first" : "event-offer-second");
            }
            if (kindChanged) configureScene(kind);
        }
        instruction.setText(defaultOf(current, run.options())
                .map(offer -> "동점은 방장 표를 따릅니다. 표가 없으면 ‘" + offer.title() + "’가 선택됩니다.")
                .orElse(""));
        var ownVote = run.voteOf(session.room().nickname()).orElse("");
        party.getChildren().setAll(run.party().orElse(List.of()).stream()
                .filter(member -> member.state() != MemberState.LEFT)
                .map(member -> {
                    var label = new Label(member.nickname() + " · HP " + member.hp() + "/" + member.maxHp());
                    label.getStyleClass().add("event-party-tag");
                    return label;
                })
                .toList());
        for (TeamOffer offer : current) {
            Button button = buttons.get(offer);
            descriptions.get(offer).setText(offer.descriptionWith(run.relic().orElse(null)));
            button.setDisable(!run.options().contains(offer.name()));
            var names = run.votes().stream().filter(vote -> vote.node().equals(offer.name()))
                    .map(vote -> vote.nickname()).toList();
            boolean selected = offer.name().equals(ownVote);
            String summary = voteSummary(selected, names);
            voters.get(offer).setText(summary);
            button.getStyleClass().remove("event-picked");
            if (selected) button.getStyleClass().add("event-picked");
            if (kind == TeamVoteKind.AMBUSH) {
                var result = session.notice().map(Notice::kind).orElse(null);
                button.pseudoClassStateChanged(RESOLVED,
                        offer == TeamOffer.AMBUSH_SKIP && result == Notice.Kind.AMBUSH_BYPASS
                        || offer == TeamOffer.AMBUSH_FIGHT && result == Notice.Kind.AMBUSH_FIGHT);
            } else {
                button.pseudoClassStateChanged(RESOLVED, false);
            }
            button.setAccessibleText(offer.title() + " · " + descriptions.get(offer).getText() + " · " + summary);
        }
        locked.setText(lockedText(kind, run.options()));
        if ((kind == TeamVoteKind.MERCHANT || kind == TeamVoteKind.CAMP)
                && run.relic().orElse(null) == TeamOffer.RELIC_WHETSTONE)
            locked.setText("튼튼한 숫돌로 HP를 지불하지 않습니다.");
    }

    /** 카드 아래 한 줄 투표 현황. 예: "✓ 내 선택 · 2표 · 하치, 우사기" */
    static String voteSummary(boolean selected, List<String> names) {
        return (selected ? "✓ 내 선택 · " : "") + names.size() + "표"
                + (names.isEmpty() ? "" : " · " + String.join(", ", names));
    }

    /**
     * 유물 후보는 서버가 무작위로 정하므로 받은 선택지를 그대로 보여 준다. 다른 투표는 고정 두 칸이고,
     * 둘 다 막혀 서버가 무료 통과를 보내면 화면 폭을 넘지 않도록 통과 칸 하나만 보인다.
     * 막힌 이유는 {@link #lockedText}가 안내한다.
     */
    static List<TeamOffer> offersOf(TeamVoteKind kind, List<String> options) {
        if (kind == TeamVoteKind.RELIC) {
            return options.stream().filter(TeamOffer::isKey).map(TeamOffer::valueOf).filter(TeamOffer::isRelic).toList();
        }
        if (options.contains(TeamOffer.EVENT_PASS.name())) return List.of(TeamOffer.EVENT_PASS);
        return kind.offers();
    }

    /** 무투표 기본값: 서버 선택지 중 화면에 있는 첫 항목. */
    static java.util.Optional<TeamOffer> defaultOf(List<TeamOffer> shown, List<String> options) {
        return shown.stream().filter(offer -> options.contains(offer.name())).findFirst();
    }

    /** 잠금 안내. 선택지 버튼이 막혔는지는 서버가 보낸 OPTIONS로만 판단한다. */
    static String lockedText(TeamVoteKind kind, List<String> options) {
        java.util.function.Predicate<TeamOffer> blocked = offer -> !options.contains(offer.name());
        if (options.contains(TeamOffer.EVENT_PASS.name())) {
            String reason = switch (kind) {
                case TRAINING -> "팀원 모두에게 강화할 카드가 한 장 이상 있어야 집중 수련을 할 수 있습니다.";
                default -> "지금은 팀원 모두가 할 수 있는 선택지가 없습니다.";
            };
            return reason + " HP와 덱을 그대로 두고 그냥 지나갑니다.";
        }
        return switch (kind) {
            case MERCHANT -> blocked.test(TeamOffer.UPGRADE)
                    ? "팀원 모두가 HP를 지불하고 강화할 카드가 한 장씩 있어야 합니다."
                    : "강화가 정해지면 HP를 먼저 지불한 뒤 각자 카드를 고릅니다.";
            case CAMP -> blocked.test(TeamOffer.REMOVE)
                    ? "팀원 모두가 HP를 지불하고, 카드 제거 후에도 덱에 카드 5장 이상이 있어야 합니다."
                    : "덱 정리가 정해지면 HP를 먼저 지불한 뒤 각자 카드를 고릅니다.";
            case SPRING -> blocked.test(TeamOffer.SPRING_BATHE)
                    ? "샘물에 카드 적시기는 팀원 모두에게 강화할 카드가 한 장 이상 있어야 합니다."
                    : "결과는 서버가 정해 모두에게 알립니다.";
            case TRAINING -> blocked.test(TeamOffer.TRAINING_FOCUS)
                    ? "집중 수련은 팀원 모두에게 강화할 카드가 한 장씩 있어야 합니다."
                    : blocked.test(TeamOffer.TRAINING_SPAR)
                    ? "실전 대련은 팀원 모두에게 서로 다른 강화할 카드가 두 장 이상 있어야 합니다."
                    : "집중 수련이 정해지면 각자 강화할 카드를 고릅니다.";
            case ELDER -> blocked.test(TeamOffer.ELDER_ADVICE)
                    ? "장로의 조언은 카드 제거 후에도 덱에 카드 5장 이상이 있어야 합니다."
                    : "장로의 조언이 정해지면 각자 제거할 카드를 고릅니다.";
            case CHIMERA_LAIR -> blocked.test(TeamOffer.LAIR_BAIT)
                    ? "미끼를 던지려면 팀원 모두 덱에 카드가 6장 이상 있어야 합니다."
                    : "미끼를 던지면 덱의 무작위 카드 한 장을 잃습니다.";
            case SHRINE, LIBRARY -> "카드를 고르는 선택지는 결과가 정해진 뒤 각자 고릅니다.";
            case ACORN_NEST, SPORE_CAVE, MYSTERY_BOX -> "결과는 서버가 정해 모두에게 알립니다.";
            case AMBUSH, RELIC -> "";
        };
    }

    /** 이벤트 종류가 바뀔 때 테마 색, 장면 그림, 제목과 묘사를 바꾼다. 그림이 없으면 테마 바탕색만 보인다. */
    private void configureScene(TeamVoteKind kind) {
        getStyleClass().removeAll(EventScenes.themeClasses());
        getStyleClass().add(EventScenes.themeClass(kind));
        backdrop.setBackground(images.image(EventScenes.backgroundPath(kind))
                .map(image -> new Background(new BackgroundImage(image, BackgroundRepeat.NO_REPEAT,
                        BackgroundRepeat.NO_REPEAT, BackgroundPosition.CENTER, COVER)))
                .orElse(null));
        title.setText(EventScenes.title(kind));
        sceneLine.setText(EventScenes.description(kind));
        var fade = new FadeTransition(Duration.millis(240), offers);
        fade.setFromValue(.45);
        fade.setToValue(1);
        fade.play();
    }
}
