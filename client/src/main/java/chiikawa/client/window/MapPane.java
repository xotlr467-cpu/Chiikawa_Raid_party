package chiikawa.client.window;

import chiikawa.client.RunLogText;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import java.util.ArrayList;
import java.util.List;

/** Five-floor map. Server options alone control which node buttons can be used. */
final class MapPane extends BorderPane implements GameWindow.Screen {
    private final GameSession session;
    private final RunClock clock;
    private final Label position = new Label();
    private final ListView<String> logs = new ListView<>();
    private final VBox voters = new VBox(4);
    private final MapCanvas canvas = new MapCanvas();

    MapPane(GameSession session, Runnable requestLeave) {
        this.session = session;
        clock = new RunClock(session);
        setPadding(new Insets(18));
        var title = new Label("다음 길을 골라주세요");
        title.getStyleClass().add("screen-title");
        var leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        position.getStyleClass().add("status-line");
        leave.setOnAction(event -> requestLeave.run());
        var legend = new Label("칸을 눌러 투표 · 마감 전 변경 가능 · 노란 테두리: 현재 / 초록 테두리: 선택 가능 / 파랑: 지나온 길");
        legend.getStyleClass().add("subtitle");
        var status = new HBox(24, position, clock, leave);
        status.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        setTop(new VBox(6, title, status, legend));
        setCenter(canvas);
        logs.setPrefWidth(300);
        logs.setMinWidth(250);
        var votesTitle = new Label("투표 현황");
        var logsTitle = new Label("판 기록 · 최근 10줄");
        votesTitle.getStyleClass().add("side-title");
        logsTitle.getStyleClass().add("side-title");
        var side = new VBox(8, votesTitle, voters, logsTitle, logs);
        side.getStyleClass().add("side-panel");
        setRight(side);
        var route = new Label("시작 → 1층 → 2층 → 3층 중간보스 → 4층 → 5층 최종보스");
        route.getStyleClass().add("map-route");
        setBottom(route);
    }

    @Override public Node node() { return this; }

    @Override public void refresh() {
        var run = session.run();
        position.setText("지금 위치: " + (run.node().equals("START") ? "시작" : run.floor() + "층 " + run.node())
                + " · 내 투표: " + run.voteOf(session.room().nickname()).orElse("아직 없음"));
        clock.refresh();
        voters.getChildren().clear();
        for (var vote : run.votes()) {
            var label = new Label(vote.nickname() + " → " + vote.node());
            label.setWrapText(true);
            label.setMaxWidth(300);
            label.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            voters.getChildren().add(label);
        }
        if (run.votes().isEmpty()) voters.getChildren().add(new Label("아직 투표가 없습니다"));
        canvas.setLayout(MapLayout.calculate(run.nodes(), run.edges(), run.node(), run.path(), run.options(), run.votes()));
        logs.getItems().setAll(run.logs().stream().map(RunLogText::format).toList());
    }

    private final class MapCanvas extends Pane {
        private MapLayout layout = new MapLayout(List.of(), List.of());
        private final List<Button> buttons = new ArrayList<>();
        private final List<Line> lines = new ArrayList<>();

        MapCanvas() { setMinSize(0, 0); setPrefSize(850, 500); }

        void setLayout(MapLayout layout) {
            this.layout = layout;
            getChildren().clear(); buttons.clear(); lines.clear();
            for (var edge : layout.edges()) {
                var line = new Line();
                line.getStyleClass().add("map-edge");
                lines.add(line); getChildren().add(line);
            }
            for (var node : layout.nodes()) {
                var entry = node.node();
                var name = new Label(entry.id() + " · " + RunLogText.node(entry));
                name.setWrapText(true);
                name.setMaxWidth(160);
                var votes = new Label(String.join("\n", node.voters()));
                votes.setWrapText(true);
                votes.setMaxWidth(180);
                votes.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
                votes.getStyleClass().add("map-voters");
                Shape symbol = switch (entry.kind()) {
                    case REST -> new Circle(7);
                    case UPGRADE -> new Polygon(0, -8, 8, 0, 0, 8, -8, 0);
                    case MID_BOSS -> new Rectangle(18, 12);
                    case FINAL_BOSS -> new Polygon(0, -9, 9, -3, 6, 9, -6, 9, -9, -3);
                    default -> new Rectangle(12, 12);
                };
                symbol.getStyleClass().add("node-symbol");
                var content = new VBox(2, new HBox(6, symbol, name), votes);
                content.setPrefWidth(180);
                var button = new Button();
                button.setGraphic(content);
                button.setAccessibleText(entry.id() + " " + RunLogText.node(entry) + " " + node.state()
                        + " 투표 " + String.join(", ", node.voters()));
                button.getStyleClass().addAll("map-node", "node-" + entry.kind().name().toLowerCase(),
                        "map-" + node.state().name().toLowerCase());
                button.setDisable(node.state() != MapLayout.State.AVAILABLE);
                button.setOnAction(event -> session.vote(entry.id()));
                buttons.add(button); getChildren().add(button);
            }
            requestLayout();
        }

        private double x(MapLayout.Point point) { return point.x() * getWidth(); }
        private double y(MapLayout.Point point) { return 45 + point.y() * Math.max(0, getHeight() - 95); }

        @Override protected void layoutChildren() {
            for (int i = 0; i < lines.size(); i++) {
                var edge = layout.edges().get(i);
                var line = lines.get(i);
                line.setStartX(x(edge.from())); line.setStartY(y(edge.from()));
                line.setEndX(x(edge.to())); line.setEndY(y(edge.to()));
            }
            for (int i = 0; i < buttons.size(); i++) {
                var point = layout.nodes().get(i).position();
                buttons.get(i).resizeRelocate(x(point) - 100, y(point) - 44, 200, 88);
            }
        }
    }
}
