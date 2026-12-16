package chiikawa.client.window;

import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.TeamVoteKind;
import chiikawa.common.protocol.RunEntries.MemberState;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javafx.animation.FadeTransition;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

/** 팀 투표 화면. 고를 수 있는 선택지와 투표 결과는 서버가 정한다. */
final class TeamVotePane extends BorderPane implements GameWindow.Screen {
    private static final PseudoClass URGENT = PseudoClass.getPseudoClass("urgent");
    private static final PseudoClass RESOLVED = PseudoClass.getPseudoClass("resolved");
    private final GameSession session;
    private final RunClock clock;
    private final HBox party = new HBox(12);
    private final Map<TeamOffer, Label> descriptions = new EnumMap<>(TeamOffer.class);
    private final Map<TeamOffer, Button> buttons = new EnumMap<>(TeamOffer.class);
    private final Map<TeamOffer, Label> voters = new EnumMap<>(TeamOffer.class);
    private final Label title = new Label();
    private final Label instruction = new Label();
    private final Label victory = new Label("중간 보스 토벌 완료!");
    private final Label subtitle = new Label("동료들과 함께 사용할 유물을 선택하세요.");
    private final Label ambushWarning = new Label("숲길에서 고블린을 발견했습니다!");
    private final Label ambushGuide = new Label("동료들과 함께 어떻게 행동할지 결정하세요.");
    private final HBox offers = new HBox(18);
    private TeamVoteKind shown;
    private List<TeamOffer> shownOffers = List.of();
    private final Label locked = new Label();

    TeamVotePane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;
        clock = new RunClock(session);
        setPadding(new Insets(24));
        title.getStyleClass().add("screen-title");
        instruction.getStyleClass().add("subtitle");
        victory.getStyleClass().add("relic-victory");
        subtitle.getStyleClass().add("relic-subtitle");
        ambushWarning.getStyleClass().add("relic-victory");
        ambushGuide.getStyleClass().add("relic-subtitle");
        var header = new VBox(6, victory, title, subtitle, clock, instruction);
        setTop(header);

        offers.setAlignment(Pos.CENTER);
        for (TeamOffer offer : TeamOffer.values()) makeOffer(offer, images);
        party.setAlignment(Pos.CENTER);
        locked.getStyleClass().add("status-line");
        var content = new VBox(18, party, offers, locked);
        content.setAlignment(Pos.CENTER);
        setCenter(content);

        var leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        leave.setOnAction(event -> requestLeave.run());
        setBottom(leave);
        clock.textProperty().addListener(observable ->
                clock.pseudoClassStateChanged(URGENT, session.run().timeLeftMs() <= 8_000));
        sceneProperty().addListener((observable, previous, scene) -> {
            if (scene == null) shown = null;
        });
    }

    private void makeOffer(TeamOffer offer, ImageCatalog images) {
        var title = new Label(offer.title());
        title.getStyleClass().add("section-title");
        var description = new Label(offer.description());
        descriptions.put(offer, description);
        description.setWrapText(true);
        description.setMaxWidth(340);
        var voteList = new Label();
        voteList.setWrapText(true);
        voteList.setMaxWidth(340);
        var button = new Button();
        button.getStyleClass().add("choice-card");
        if (offer.isRelic()) {
            int tile = List.of(TeamOffer.RELIC_HERB_POUCH, TeamOffer.RELIC_BELL,
                    TeamOffer.RELIC_HERB_MAP, TeamOffer.RELIC_WHETSTONE, TeamOffer.RELIC_DETOUR,
                    TeamOffer.RELIC_TENT, TeamOffer.RELIC_BANNER, TeamOffer.RELIC_ACORN).indexOf(offer);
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
            artwork.setFitWidth(148);
            artwork.setFitHeight(148);
            var picture = new StackPane(artwork);
            picture.setMinHeight(148);
            picture.getStyleClass().add("relic-picture");
            title.getStyleClass().add("relic-name");
            description.getStyleClass().add("relic-description");
            voteList.getStyleClass().add("relic-voters");
            for (Label label : List.of(description, voteList)) {
                label.setPrefWidth(246);
                label.setMaxWidth(246);
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
            }
            description.setMinHeight(46);
            voteList.setMinHeight(58);
            var panel = new VBox(6, picture, title, description, voteList);
            panel.setAlignment(Pos.TOP_CENTER);
            button.setGraphic(panel);
            button.getStyleClass().addAll("relic-offer", shield ? "relic-shield" : "relic-campfire");
            button.setMinSize(276, 316);
            button.setPrefSize(276, 316);
            button.setMaxSize(276, 316);
        } else if (offer == TeamOffer.AMBUSH_SKIP || offer == TeamOffer.AMBUSH_FIGHT) {
            boolean bypass = offer == TeamOffer.AMBUSH_SKIP;
            description.setText(bypass ? "전투를 피하고 다음 경로로 이동합니다."
                    : "고블린과 싸워 승리하면 일반 전투 보상 카드를 획득합니다.");
            title.getStyleClass().add("relic-name");
            description.getStyleClass().add("relic-description");
            voteList.getStyleClass().add("relic-voters");
            for (Label label : List.of(description, voteList)) {
                label.setPrefWidth(236);
                label.setMaxWidth(236);
                label.setAlignment(Pos.CENTER);
                label.setTextAlignment(TextAlignment.CENTER);
            }
            description.setMinHeight(46);
            voteList.setMinHeight(67);
            var panel = new VBox(6, title, description, voteList);
            panel.setAlignment(Pos.TOP_CENTER);
            button.setGraphic(panel);
            button.getStyleClass().addAll("relic-offer", bypass ? "ambush-bypass" : "ambush-fight");
            button.setMinSize(272, 180);
            button.setPrefSize(272, 180);
            button.setMaxSize(272, 180);
        } else {
            button.setGraphic(new VBox(12, title, description, voteList));
            button.setPrefSize(405, 154);
        }
        button.setOnAction(event -> session.vote(offer.name()));
        buttons.put(offer, button);
        voters.put(offer, voteList);
    }

    @Override public Node node() { return this; }

    @Override public void refresh() {
        clock.refresh();
        var run = session.run();
        TeamVoteKind kind = run.teamVoteKind();
        boolean relic = kind == TeamVoteKind.RELIC;
        boolean illustrated = relic || kind == TeamVoteKind.AMBUSH;
        List<TeamOffer> current = offersOf(kind, run.options());
        if (shown != kind || !current.equals(shownOffers)) {
            boolean kindChanged = shown != kind;
            shown = kind;
            shownOffers = current;
            title.setText(relic ? "팀 유물 선택" : kind.title());
            offers.getChildren().setAll(current.stream().map(buttons::get).toList());
            if (kindChanged) configureLayout(kind);
        }
        instruction.setText(defaultOf(current, run.options())
                .map(offer -> "동점은 방장 표를 따릅니다. 표가 없으면 ‘" + offer.title() + "’가 선택됩니다.")
                .orElse(""));
        var ownVote = run.voteOf(session.room().nickname()).orElse("");
        party.getChildren().setAll(run.party().orElse(List.of()).stream()
                .filter(member -> member.state() != MemberState.LEFT)
                .map(member -> {
                    var label = new Label(member.nickname() + " · HP " + member.hp() + "/" + member.maxHp());
                    if (illustrated) label.getStyleClass().add("relic-party-tag");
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
            String summary = illustrated
                    ? (selected ? "✓ 내 선택 · " : "") + names.size() + "표"
                        + (names.isEmpty() ? "" : "\n" + String.join(", ", names))
                    : (selected ? "내 선택 · " : "") + (names.isEmpty() ? "아직 투표 없음" : String.join(", ", names));
            voters.get(offer).setText(summary);
            button.getStyleClass().remove("event-picked");
            if (selected) button.getStyleClass().add("event-picked");
            if (kind == TeamVoteKind.AMBUSH) {
                var result = session.notice().map(Notice::kind).orElse(null);
                button.pseudoClassStateChanged(RESOLVED,
                        offer == TeamOffer.AMBUSH_SKIP && result == Notice.Kind.AMBUSH_BYPASS
                        || offer == TeamOffer.AMBUSH_FIGHT && result == Notice.Kind.AMBUSH_FIGHT);
            }
            button.setAccessibleText(offer.title() + " · " + descriptions.get(offer).getText() + " · " + summary);
        }
        locked.setText(lockedText(kind, run.options()));
        if ((kind == TeamVoteKind.MERCHANT || kind == TeamVoteKind.CAMP)
                && run.relic().orElse(null) == TeamOffer.RELIC_WHETSTONE)
            locked.setText("튼튼한 숫돌로 HP를 지불하지 않습니다.");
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

    private void configureLayout(TeamVoteKind kind) {
        boolean relic = kind == TeamVoteKind.RELIC;
        boolean ambush = kind == TeamVoteKind.AMBUSH;
        boolean illustrated = relic || ambush;
        getStyleClass().removeAll("relic-altar", "ambush-crossroads");
        if (relic) getStyleClass().add("relic-altar");
        if (ambush) getStyleClass().add("ambush-crossroads");
        var header = (VBox) getTop();
        var content = (VBox) getCenter();
        // The party row belongs to the header at the crossroads and to the center elsewhere.
        header.getChildren().remove(party);
        content.getChildren().remove(party);
        clock.getStyleClass().remove("relic-clock");
        if (illustrated) clock.getStyleClass().add("relic-clock");
        header.setAlignment(illustrated ? Pos.TOP_CENTER : Pos.TOP_LEFT);
        header.setSpacing(illustrated ? 5 : 8);
        header.getChildren().setAll(switch (kind) {
            case RELIC -> List.of(victory, title, subtitle, instruction, clock);
            case AMBUSH -> List.of(title, ambushWarning, ambushGuide, instruction, clock, party);
            default -> List.of(title, instruction, clock);
        });
        offers.setSpacing(ambush ? 310 : 18);
        content.getChildren().setAll(switch (kind) {
            case RELIC -> List.of(offers, party);
            case AMBUSH -> List.of(offers);
            default -> List.of(party, offers, locked);
        });
        content.setSpacing(relic ? 14 : 18);
        if (relic) {
            var fade = new FadeTransition(Duration.millis(240), offers);
            fade.setFromValue(.45);
            fade.setToValue(1);
            fade.play();
        }
    }
}
