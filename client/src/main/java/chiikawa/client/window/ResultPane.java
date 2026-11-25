package chiikawa.client.window;

import chiikawa.client.BattleLogText;
import chiikawa.client.BattleView;
import chiikawa.common.model.RunPhase;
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
 * 결과 화면. 다시 하기 동의를 모은 뒤 서버 승인으로 로비에 복귀한다.
 * BattleView에 남은 마지막 상태만 그린다.
 */
final class ResultPane implements GameWindow.Screen {
    private final GameSession session;
    private final ImageCatalog images;
    private final Label outcome = new Label();
    private final Label round = new Label();
    private final Label rematchStatus = new Label();
    private final Button rematch = new Button("다시 하기");
    private final VBox combatants = new VBox(10);
    private final VBox logLines = new VBox(6);
    private final BorderPane root = new BorderPane();

    ResultPane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;
        this.images = images;

        outcome.getStyleClass().add("result-title");
        round.getStyleClass().add("subtitle");
        VBox header = new VBox(4, outcome, round);
        header.setAlignment(Pos.CENTER);

        Label stateTitle = new Label("마지막 상태");
        stateTitle.getStyleClass().add("section-title");
        ScrollPane stateScroll = new ScrollPane(combatants);
        stateScroll.setFitToWidth(true);
        stateScroll.setMinHeight(0);
        VBox.setVgrow(stateScroll, Priority.ALWAYS);
        VBox statePanel = new VBox(12, stateTitle, stateScroll);
        statePanel.setMinHeight(0);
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
        body.setMinHeight(0);

        Button leave = new Button("나가기");
        leave.getStyleClass().add("primary-button");
        leave.setOnAction(event -> requestLeave.run());
        rematch.setOnAction(event -> session.rematch());
        rematch.setAccessibleText("다시 하기 · 모두 동의하면 로비로 돌아갑니다");
        rematchStatus.setWrapText(true);
        HBox buttons = new HBox(12, rematch, leave);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        root.setTop(header);
        root.setCenter(body);
        root.setBottom(new VBox(6, rematchStatus, buttons));
        BorderPane.setMargin(body, new Insets(16, 0, 16, 0));
        root.setPadding(new Insets(20));
    }

    @Override
    public Node node() {
        return root;
    }

    @Override
    public void refresh() {
        rematch.setDisable(!session.canRematch());
        rematchStatus.setText(session.rematchPending() ? "다시 하기 요청을 확인하는 중입니다"
                : !session.rematchWaiting().isEmpty() ? "다시 하기 대기: " + String.join(", ", session.rematchWaiting())
                : "모두 다시 하기를 누르면 연결을 유지한 채 로비로 돌아갑니다");
        BattleView battle = session.battle();
        boolean victory = session.run().phase().orElse(null) == RunPhase.VICTORY;
        outcome.setText(victory ? "최종 승리!" : session.run().floor() + "층에서 패배");
        outcome.getStyleClass().removeAll("result-victory", "result-defeat");
        outcome.getStyleClass().add(victory ? "result-victory" : "result-defeat");
        round.setText("총 " + session.run().totalRounds() + "라운드 · 지나온 길: " + String.join(" → ", session.run().path()));
        round.setWrapText(true);

        MonsterEntry monster = battle.monster();
        combatants.getChildren().clear();
        if (monster != null) {
            var picture = battle.monsterKind() == null ? images.monster(monster.name(), 64)
                    : images.monster(battle.monsterKind(), monster.name(), 64);
            combatants.getChildren().add(row(picture, monster.name(), "몬스터",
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
        nameLabel.setWrapText(true);
        nameLabel.setMinWidth(0);
        nameLabel.setMaxWidth(Double.MAX_VALUE);
        Label kindLabel = new Label(kind);
        kindLabel.getStyleClass().add("subtitle");
        VBox who = new VBox(2, nameLabel, kindLabel);
        who.setMinWidth(140);
        who.setPrefWidth(170);
        who.setMaxWidth(Double.MAX_VALUE);

        ProgressBar bar = new ProgressBar(maxHp == 0 ? 0 : (double) hp / maxHp);
        bar.setPrefWidth(110);
        bar.getStyleClass().add("hp-bar");
        Label hpLabel = new Label("HP " + hp + " / " + maxHp);
        hpLabel.setMinWidth(Region.USE_PREF_SIZE);
        Label stateLabel = new Label(state);
        stateLabel.setMinWidth(Region.USE_PREF_SIZE);

        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        VBox details = new VBox(4, who, bar, new HBox(12, hpLabel, stateLabel));
        HBox.setHgrow(details, Priority.ALWAYS);
        HBox row = new HBox(16, picture, details, gap);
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
