package chiikawa.client.window;

import chiikawa.common.protocol.BattleEntries;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * 전투 화면. 왼쪽에 우리 편, 오른쪽에 몬스터를 세우고 아래에 손패를 펼친다.
 * 전투 기록은 버튼으로 열고 닫으며, 다시 누를 때까지 열린 채로 둔다.
 * Server state rendered on the FX thread; timers only update the countdown display.
 */
public final class BattlePane extends BorderPane implements GameWindow.Screen {
    static final double PLAYER_IMAGE = 120;
    static final double MONSTER_IMAGE = 185;

    private final GameSession session;
    private final ImageCatalog images;
    private final Label heading = new Label();
    private final Label clock = new Label();
    private final HBox party = new HBox(14);
    private final StackPane foe = new StackPane();
    private final Button endTurn = new Button("턴 종료");
    private final ToggleButton logToggle = new ToggleButton("전투 기록");
    private final ListView<String> logs = new ListView<>();
    private final VBox history;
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
        setPadding(new Insets(10, 12, 6, 12));
        heading.getStyleClass().add("battle-heading");
        heading.setWrapText(true);
        var leave = new Button("나가기");
        leave.setOnAction(event -> session.leave());
        endTurn.getStyleClass().add("primary-button");
        endTurn.setOnAction(event -> session.endTurn());
        logToggle.setAccessibleText("전투 기록 보기");
        logToggle.selectedProperty().addListener((observable, was, open) -> showHistory(open));
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var toolbar = new HBox(14, heading, spacer, clock, logToggle, endTurn, leave);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.setPadding(new Insets(0, 0, 8, 0));
        setTop(toolbar);

        party.setAlignment(Pos.BOTTOM_LEFT);
        foe.setAlignment(Pos.BOTTOM_CENTER);
        var middle = new Region();
        HBox.setHgrow(middle, Priority.ALWAYS);
        var stage = new HBox(20, party, middle, foe);
        stage.setAlignment(Pos.BOTTOM_CENTER);
        stage.setPadding(new Insets(10, 24, 10, 24));
        stage.getStyleClass().add("battle-stage");
        setCenter(stage);

        logs.setPrefWidth(300);
        VBox.setVgrow(logs, Priority.ALWAYS);
        history = new VBox(6, new Label("전투 기록 · 최근 10줄"), logs);
        history.setPadding(new Insets(0, 0, 0, 10));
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

    /** 기록 창은 버튼을 다시 누를 때까지 열린 채로 둔다. 화면을 다시 그려도 바뀌지 않는다. */
    private void showHistory(boolean open) {
        setRight(open ? history : null);
        logToggle.setText(open ? "전투 기록 닫기" : "전투 기록");
    }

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
        heading.getStyleClass().remove("my-turn-text");
        if (session.canAct()) heading.getStyleClass().add("my-turn-text");
        refreshClock();
        endTurn.setDisable(!session.canAct());
        effects.clear();
        if (hpAnimation != null) hpAnimation.stop();
        hpAnimation = new Timeline();
        targets.clear();
        party.getChildren().clear();
        foe.getChildren().clear();

        int order = 0;
        for (var player : battle.players()) {
            order += 1;
            String state = switch (player.state()) {
                case "DOWN" -> " · 쓰러짐";
                case "LEFT" -> " · 연결 끊김";
                default -> "";
            };
            var name = new Label("P" + order + " " + player.nickname() + state);
            name.getStyleClass().add("fighter-name");
            var body = new VBox(4, images.character(player.character(), PLAYER_IMAGE), name,
                    hp(player.nickname(), player.hp(), player.maxHp(), 150),
                    small("보호막 " + player.shield() + " · 강화 " + player.buff() + " · 기력 " + player.energy()),
                    small("손패 " + player.handSize() + " · 덱 " + player.deckSize() + " · 버림 " + player.discardSize()));
            body.setAlignment(Pos.BOTTOM_CENTER);
            var box = fighter(player.nickname(), body);
            if (!"ALIVE".equals(player.state())) box.setOpacity(0.45);
            if (session.canAct() && player.nickname().equals(battle.nickname())) box.getStyleClass().add("my-turn");
            party.getChildren().add(box);
        }

        var monster = battle.monster();
        if (monster != null) {
            var picture = battle.monsterKind() == null ? images.monster(monster.name(), MONSTER_IMAGE)
                    : images.monster(battle.monsterKind(), monster.name(), MONSTER_IMAGE);
            var intent = new Label("다음 행동: " + monster.intent().displayName() + " · " + monster.intent().description());
            intent.getStyleClass().add("monster-intent");
            intent.setWrapText(true);
            intent.setMaxWidth(280);
            var name = new Label(monster.name());
            name.getStyleClass().add("fighter-name");
            var body = new VBox(4, intent, picture, name,
                    hp(BattleEntries.MONSTER_TARGET, monster.hp(), monster.maxHp(), 260),
                    small("보호막 " + monster.shield() + " · 강화 " + monster.buff()));
            body.setAlignment(Pos.BOTTOM_CENTER);
            foe.getChildren().add(fighter(BattleEntries.MONSTER_TARGET, body));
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

    private Node hp(String target, int hp, int maxHp, double width) {
        double value = maxHp <= 0 ? 0 : (double) hp / maxHp;
        var bar = new ProgressBar(displayedHp.getOrDefault(target, value));
        bar.setPrefWidth(width);
        bar.getStyleClass().add("hp-bar");
        hpAnimation.getKeyFrames().add(new KeyFrame(Duration.millis(180), new KeyValue(bar.progressProperty(), value)));
        displayedHp.put(target, value);
        var text = new Label(hp + " / " + maxHp);
        text.getStyleClass().add("hp-text");
        var box = new VBox(1, bar, text);
        box.setAlignment(Pos.CENTER);
        return box;
    }

    /** 한 명(또는 몬스터)의 자리. 효과 숫자와 흔들림이 이 칸에 붙는다. */
    private StackPane fighter(String target, VBox body) {
        body.setPadding(new Insets(8));
        var box = new StackPane(body);
        box.getStyleClass().add("fighter");
        box.setMaxHeight(Region.USE_PREF_SIZE);
        targets.put(target, box);
        return box;
    }

    private static Label small(String value) {
        var label = new Label(value);
        label.getStyleClass().add("fighter-stat");
        return label;
    }
}
