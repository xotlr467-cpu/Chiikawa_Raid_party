package chiikawa.client.window;

import chiikawa.common.protocol.BattleEntries;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/** Server state rendered on the FX thread; timers only update the countdown display. */
public final class BattlePane extends BorderPane implements GameWindow.Screen {
    private final GameSession session;
    private final ImageCatalog images;
    private final Label heading = new Label();
    private final Label clock = new Label();
    private final HBox actors = new HBox(10);
    private final HBox players = new HBox(10);
    private final Button endTurn = new Button("턴 종료");
    private final ListView<String> logs = new ListView<>();
    private final HandPane hand;
    private final EffectLayer effects = new EffectLayer();
    private final Map<String, StackPane> targets = new HashMap<>();
    private final Map<String, Double> displayedHp = new HashMap<>();
    private final Timeline countdown;
    private Timeline hpAnimation;
    private List<String> shownLogs = List.of();

    public BattlePane(GameSession session, ImageCatalog images) {
        this.session = session;
        this.images = images;
        hand = new HandPane(session, images);
        setPadding(new Insets(12));
        heading.getStyleClass().add("battle-heading");
        var leave = new Button("나가기");
        leave.setOnAction(event -> session.leave());
        endTurn.setOnAction(event -> session.endTurn());
        heading.setWrapText(true);
        var toolbar = new VBox(4, heading, new HBox(18, clock, endTurn, leave));
        toolbar.setPadding(new Insets(0, 0, 10, 0));
        setTop(toolbar);
        var center = new VBox(10, actors, players);
        setCenter(center);
        logs.setPrefWidth(310);
        logs.setMinWidth(275);
        logs.setMaxWidth(360);
        VBox.setVgrow(logs, Priority.ALWAYS);
        var history = new VBox(6, new Label("전투 기록 · 최근 10줄"), logs);
        history.setPadding(new Insets(0, 0, 0, 10));
        setRight(history);
        setBottom(hand);
        countdown = new Timeline(new KeyFrame(Duration.millis(250), event -> refreshClock()));
        countdown.setCycleCount(Timeline.INDEFINITE);
        sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (newScene == null) {
                countdown.stop();
                effects.clear();
                if (hpAnimation != null) hpAnimation.stop();
                displayedHp.clear();
            } else countdown.play();
        });
    }

    @Override public Node node() { return this; }

    @Override public void refresh() {
        var battle = session.battle();
        String location = session.run().mapNode(session.run().node()).map(node -> session.run().floor() + "층 · "
                + switch (node.kind()) {
                    case MID_BOSS -> "중간보스";
                    case FINAL_BOSS -> "최종보스";
                    default -> "일반";
                } + " · " + (battle.monster() == null ? "" : battle.monster().name()) + " · ").orElse("");
        heading.setText(location + "라운드 " + battle.round() + " · 차례: "
                + (BattleEntries.MONSTER_TARGET.equals(battle.turn()) ? "몬스터" : battle.turn())
                + (session.canAct() ? " · 내 차례!" : ""));
        heading.getStyleClass().remove("my-turn");
        if (session.canAct()) heading.getStyleClass().add("my-turn");
        refreshClock();
        endTurn.setDisable(!session.canAct());
        effects.clear();
        if (hpAnimation != null) hpAnimation.stop();
        hpAnimation = new Timeline();
        targets.clear();
        actors.getChildren().clear();
        players.getChildren().clear();
        var monster = battle.monster();
        if (monster != null) {
            var details = new VBox(4, new Label(monster.name()),
                    hp(BattleEntries.MONSTER_TARGET, monster.hp(), monster.maxHp()),
                    new Label("보호막 " + monster.shield() + " · 강화 " + monster.buff()),
                    text("다음 행동: " + monster.intent().displayName() + " · " + monster.intent().description()));
            var picture = battle.monsterKind() == null ? images.monster(monster.name(), 80)
                    : images.monster(battle.monsterKind(), monster.name(), 80);
            var body = new VBox(new HBox(12, picture, details));
            HBox.setHgrow(details, Priority.ALWAYS);
            var box = panel(BattleEntries.MONSTER_TARGET, body);
            box.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(box, Priority.ALWAYS);
            actors.getChildren().add(box);
        }
        int order = 0;
        for (var player : battle.players()) {
            String state = switch (player.state()) {
                case "DOWN" -> "쓰러짐";
                case "LEFT" -> "연결 끊김";
                default -> "살아 있음";
            };
            var body = new VBox(4, text("P" + (++order) + " · " + player.nickname()),
                    new HBox(6, images.character(player.character(), 48), text(player.character().displayName() + " · " + state)),
                    hp(player.nickname(), player.hp(), player.maxHp()),
                    new Label("보호막 " + player.shield() + " · 강화 " + player.buff() + " · 기력 " + player.energy()),
                    text("손패 " + player.handSize() + " · 덱 " + player.deckSize() + " · 버림 " + player.discardSize()));
            var box = panel(player.nickname(), body);
            if (!"ALIVE".equals(player.state())) box.setOpacity(0.5);
            if (session.canAct() && player.nickname().equals(battle.nickname())) box.getStyleClass().add("my-turn");
            HBox.setHgrow(box, Priority.ALWAYS);
            box.setMinWidth(0);
            players.getChildren().add(box);
        }
        hpAnimation.play();
        var lines = session.battleLogLines();
        if (!shownLogs.equals(lines)) {
            logs.getItems().setAll(lines);
            if (!lines.isEmpty()) logs.scrollTo(lines.size() - 1);
            shownLogs = lines;
        }
        hand.refresh();
        effects.show(session.takeChanges(), targets, endTurn);
    }

    private void refreshClock() {
        clock.setText("남은 시간 " + ((session.battle().timeLeftMs() + 999) / 1000) + "초");
    }

    private Node hp(String target, int hp, int maxHp) {
        double value = maxHp <= 0 ? 0 : (double) hp / maxHp;
        var bar = new ProgressBar(displayedHp.getOrDefault(target, value));
        bar.setMaxWidth(Double.MAX_VALUE);
        hpAnimation.getKeyFrames().add(new KeyFrame(Duration.millis(180), new KeyValue(bar.progressProperty(), value)));
        displayedHp.put(target, value);
        return new VBox(2, new Label("HP " + hp + " / " + maxHp), bar);
    }

    private StackPane panel(String target, VBox body) {
        body.setPadding(new Insets(10));
        var box = new StackPane(body);
        box.getStyleClass().add("battle-panel");
        targets.put(target, box);
        return box;
    }

    private static Label text(String value) {
        var label = new Label(value);
        label.setWrapText(true);
        return label;
    }
}
