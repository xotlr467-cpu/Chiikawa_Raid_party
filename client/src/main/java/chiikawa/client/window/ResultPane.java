package chiikawa.client.window;

import chiikawa.client.BattleLogText;
import chiikawa.client.BattleView;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 결과 화면 (contracts/screens.md 4번). 전투가 끝난 뒤에도 방은 그대로이므로 나가기만 할 수 있다.
 * BattleView에 남은 마지막 상태만 그린다.
 */
final class ResultPane implements GameWindow.Screen {
    private final GameSession session;
    private final ImageCatalog images;
    private final Label outcome = new Label();
    private final Label round = new Label();
    private final VBox combatants = new VBox(10);
    private final VBox logLines = new VBox(6);
    private final BorderPane root = new BorderPane();

    ResultPane(GameSession session, ImageCatalog images) {
        this.session = session;
        this.images = images;

        outcome.getStyleClass().add("result-title");
        round.getStyleClass().add("subtitle");
        VBox header = new VBox(4, outcome, round);
        header.setAlignment(Pos.CENTER);

        Label stateTitle = new Label("마지막 상태");
        stateTitle.getStyleClass().add("section-title");
        VBox statePanel = new VBox(12, stateTitle, combatants);
        statePanel.getStyleClass().add("panel");
        HBox.setHgrow(statePanel, Priority.ALWAYS);

        Label logTitle = new Label("전투 기록");
        logTitle.getStyleClass().add("section-title");
        ScrollPane logScroll = new ScrollPane(logLines);
        logScroll.setFitToWidth(true);
        logScroll.getStyleClass().add("log-scroll");
        VBox.setVgrow(logScroll, Priority.ALWAYS);
        VBox logPanel = new VBox(12, logTitle, logScroll);
        logPanel.getStyleClass().add("panel");
        logPanel.setPrefWidth(480);
        logPanel.setMinWidth(480);

        HBox body = new HBox(24, statePanel, logPanel);

        Button leave = new Button("나가기");
        leave.getStyleClass().add("primary-button");
        leave.setOnAction(event -> session.leave());
        HBox buttons = new HBox(leave);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        root.setTop(header);
        root.setCenter(body);
        root.setBottom(buttons);
        BorderPane.setMargin(body, new Insets(24, 0, 24, 0));
        root.setPadding(new Insets(32));
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void refresh() {
        BattleView battle = session.battle();
        boolean victory = battle.result().equals("VICTORY");
        outcome.setText(victory ? "승리!" : "패배…");
        outcome.getStyleClass().removeAll("result-victory", "result-defeat");
        outcome.getStyleClass().add(victory ? "result-victory" : "result-defeat");
        round.setText("마지막 라운드 " + battle.round());

        MonsterEntry monster = battle.monster();
        combatants.getChildren().clear();
        if (monster != null) {
            combatants.getChildren().add(row(images.monster(monster.name(), 64), monster.name(), "몬스터",
                    monster.hp(), monster.maxHp(), monster.hp() == 0 ? "쓰러짐" : "남음"));
        }
        String me = session.room().nickname();
        for (BattlePlayerEntry player : battle.players()) {
            String name = player.nickname() + (player.nickname().equals(me) ? " (나)" : "");
            combatants.getChildren().add(row(images.character(player.character(), 64), name,
                    player.character().displayName(), player.hp(), player.maxHp(), stateText(player.state())));
        }

        String monsterName = monster == null ? null : monster.name();
        logLines.getChildren().clear();
        for (Message log : battle.logs()) {
            Label line = new Label(BattleLogText.format(log, monsterName));
            line.setWrapText(true);
            logLines.getChildren().add(line);
        }
    }

    private static Node row(Node picture, String name, String kind, int hp, int maxHp, String state) {
        Label nameLabel = new Label(name);
        nameLabel.getStyleClass().add("player-name");
        nameLabel.setMinWidth(Region.USE_PREF_SIZE);
        Label kindLabel = new Label(kind);
        kindLabel.getStyleClass().add("subtitle");
        VBox who = new VBox(2, nameLabel, kindLabel);
        who.setMinWidth(200);

        ProgressBar bar = new ProgressBar(maxHp == 0 ? 0 : (double) hp / maxHp);
        bar.setPrefWidth(180);
        bar.getStyleClass().add("hp-bar");
        Label hpLabel = new Label("HP " + hp + " / " + maxHp);
        hpLabel.setMinWidth(Region.USE_PREF_SIZE);
        Label stateLabel = new Label(state);
        stateLabel.setMinWidth(Region.USE_PREF_SIZE);

        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox row = new HBox(16, picture, who, bar, hpLabel, gap, stateLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("player-row");
        return row;
    }

    private static String stateText(String state) {
        return switch (state) {
            case "ALIVE" -> "생존";
            case "DOWN" -> "쓰러짐";
            case "LEFT" -> "연결 끊김";
            default -> state;
        };
    }
}
