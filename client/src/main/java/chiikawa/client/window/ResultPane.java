package chiikawa.client.window;

import chiikawa.client.BattleLogText;
import chiikawa.client.ResultStatsText;
import chiikawa.common.model.RunPhase;
import java.util.List;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** 1280×680 결과 화면. 수신 통계·마지막 상태·최근 세 기록을 스크롤 없이 그린다. */
final class ResultPane implements GameWindow.Screen {
    private final GameSession session;
    private final Label outcome = new Label();
    private final Label round = new Label();
    private final Label rematchStatus = new Label();
    private final Button rematch = new Button("다시 하기");
    private final VBox statsPanel = new VBox(8);
    private final VBox combatants = new VBox(8);
    private final VBox logLines = new VBox(8);
    private final BorderPane root = new BorderPane();
    private final VictoryPortraits portraits;

    ResultPane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;
        portraits = new VictoryPortraits(images);
        outcome.getStyleClass().add("result-title");
        round.getStyleClass().add("subtitle");
        round.setWrapText(true);
        VBox header = new VBox(4, outcome, round);
        header.setAlignment(Pos.CENTER);

        statsPanel.getStyleClass().add("panel");
        statsPanel.setStyle("-fx-padding: 14 18;");
        VBox statePanel = panel("마지막 상태", combatants);
        VBox logPanel = panel("전투 기록 · 최근 3개", logLines);
        HBox details = new HBox(16, statePanel, logPanel);
        statePanel.setPrefWidth(560); logPanel.setPrefWidth(660);
        HBox.setHgrow(statePanel, Priority.ALWAYS); HBox.setHgrow(logPanel, Priority.ALWAYS);
        VBox body = new VBox(14, statsPanel, details);

        Button leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        rematch.getStyleClass().add("primary-button");
        leave.setOnAction(event -> requestLeave.run());
        rematch.setOnAction(event -> session.rematch());
        rematch.setAccessibleText("다시 하기 · 모두 동의하면 로비로 돌아갑니다");
        rematchStatus.setWrapText(true);
        HBox buttons = new HBox(12, rematch, leave);
        buttons.setAlignment(Pos.CENTER_RIGHT);
        HBox summary = new HBox(20, header, portraits);
        summary.setAlignment(Pos.CENTER);
        root.setTop(summary); root.setCenter(body);
        root.setBottom(new VBox(6, rematchStatus, buttons));
        BorderPane.setMargin(body, new Insets(12, 0, 12, 0));
        root.setPadding(new Insets(20));
    }

    private static VBox panel(String title, VBox content) {
        VBox panel = new VBox(10, title(title), content);
        panel.getStyleClass().add("panel");
        panel.setStyle("-fx-padding: 14 18;");
        panel.setMinWidth(0);
        return panel;
    }
    private static Label title(String text) {
        Label label = new Label(text); label.getStyleClass().add("section-title"); return label;
    }
    @Override public Node node() { return root; }

    @Override public void refresh() {
        rematch.setDisable(!session.canRematch());
        rematchStatus.setText(session.rematchPending() ? "다시 하기 요청을 확인하는 중입니다"
                : !session.rematchWaiting().isEmpty() ? "다시 하기 대기: " + String.join(", ", session.rematchWaiting())
                : "모두 다시 하기를 누르면 연결을 유지한 채 로비로 돌아갑니다");
        boolean victory = session.run().phase().orElse(null) == RunPhase.VICTORY;
        portraits.refresh(session, victory);
        outcome.setText(victory ? "최종 승리!" : session.run().floor() + "층에서 패배");
        outcome.getStyleClass().removeAll("result-victory", "result-defeat");
        outcome.getStyleClass().add(victory ? "result-victory" : "result-defeat");
        round.setText("총 " + session.run().totalRounds() + "라운드 · 지나온 길: " + String.join(" → ", session.run().path()));

        statsPanel.getChildren().setAll(title("이번 판 통계"));
        session.run().stats().ifPresentOrElse(stats -> {
            GridPane table = new GridPane(); table.setHgap(8); table.setVgap(7);
            table.getColumnConstraints().add(new ColumnConstraints(280));
            for (int i = 0; i < 6; i++) table.getColumnConstraints().add(new ColumnConstraints(140));
            addCells(table, 0, ResultStatsText.HEADERS, true);
            for (int i = 0; i < stats.players().size(); i++) {
                addCells(table, i + 1, ResultStatsText.cells(stats.players().get(i)), false);
            }
            statsPanel.getChildren().add(table);
            var awards = ResultStatsText.awards(stats);
            if (!awards.isEmpty()) {
                Label leaders = new Label(String.join("   ·   ", awards));
                leaders.setWrapText(true); statsPanel.getChildren().add(leaders);
            }
            Label note = new Label("피해는 몬스터 HP 감소 · 준 보호막은 자신 포함 · 막음은 본인 보호막 · 회복은 카드 실제 회복");
            note.getStyleClass().add("subtitle"); statsPanel.getChildren().add(note);
        }, () -> statsPanel.getChildren().add(new Label("통계를 기다리고 있습니다")));

        var battle = session.battle(); var monster = battle.monster();
        combatants.getChildren().clear();
        if (monster != null) combatants.getChildren().add(line(monster.name() + " · HP " + monster.hp() + " / " + monster.maxHp()));
        for (var player : battle.players()) {
            String state = switch (player.state()) { case "LEFT" -> "나감"; case "DOWN" -> "쓰러짐"; default -> "생존"; };
            combatants.getChildren().add(line(player.nickname() + " · HP " + player.hp() + " / " + player.maxHp() + " · " + state));
        }
        logLines.getChildren().clear();
        var logs = battle.logs();
        for (var log : logs.subList(Math.max(0, logs.size() - 3), logs.size())) {
            logLines.getChildren().add(line(BattleLogText.format(log, monster == null ? null : monster.name())));
        }
    }
    private static void addCells(GridPane table, int row, List<String> cells, boolean header) {
        for (int column = 0; column < cells.size(); column++) {
            Label cell = new Label(cells.get(column));
            if (header) cell.setStyle("-fx-font-weight: normal;");
            cell.setMinWidth(0); cell.setMaxWidth(Double.MAX_VALUE);
            cell.setTooltip(new Tooltip(cells.get(column)));
            table.add(cell, column, row);
        }
    }
    private static Label line(String text) {
        Label label = new Label(text); label.setMinWidth(0); label.setMaxWidth(Double.MAX_VALUE);
        label.setTooltip(new Tooltip(text)); return label;
    }
}
