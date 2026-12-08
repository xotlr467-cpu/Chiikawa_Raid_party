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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Five-floor map. Server options alone control which node buttons can be used. */
final class MapPane extends BorderPane implements GameWindow.Screen {
    private final GameSession session;
    private final ImageCatalog images;
    private final RunClock clock;
    private final Label position = new Label();
    private final ListView<String> logs = new ListView<>();
    private final VBox voters = new VBox(4);
    /** 013: 동료 초상화와 HP. 서버 RUN_STATE의 party 항목만 보여 준다. */
    private final VBox party = new VBox(4);
    private Object shownParty;
    /** 휴식 칸 설명. 서버 규칙(최대 HP의 30%, 내림)과 같은 말이다. */
    static final String REST_HINT = "최대 HP의 30% 회복";
    private static final double PORTRAIT_SIZE = 28;
    private final MapCanvas canvas = new MapCanvas();
    /** 칸 안 캐릭터 표시 크기. 세 명이 한 칸에 몰려도 200×88 칸 안에 들어간다. */
    private static final double MARKER_SIZE = 42;

    MapPane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;
        this.images = images;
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
        var partyTitle = new Label("동료 HP");
        partyTitle.getStyleClass().add("side-title");
        party.getStyleClass().add("map-party");
        var votesTitle = new Label("투표 현황");
        var logsTitle = new Label("판 기록 · 최근 10줄");
        votesTitle.getStyleClass().add("side-title");
        logsTitle.getStyleClass().add("side-title");
        var side = new VBox(8, partyTitle, party, votesTitle, voters, logsTitle, logs);
        side.getStyleClass().add("side-panel");
        setRight(side);
        var route = new Label("시작 → 1층 → 2층 → 3층 중간보스 → 4층 → 5층 최종보스");
        route.getStyleClass().add("map-route");
        setBottom(route);
        // 지도를 떠나면 칸 안의 대기 모션을 멈추고 버린다. 다시 오면 새로 만든다.
        sceneProperty().addListener((observable, oldScene, scene) -> {
            if (scene == null) canvas.release();
        });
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
        Map<String, chiikawa.common.model.Character> characters = new HashMap<>();
        for (var player : session.room().players()) {
            if (player.character() != null) characters.put(player.nickname(), player.character());
        }
        showParty(run.party(), characters, session.room().nickname());
        canvas.setLayout(MapLayout.calculate(run.nodes(), run.edges(), run.node(), run.path(), run.options(), run.votes()),
                characters);
        logs.getItems().setAll(run.logs().stream().map(RunLogText::format).toList());
    }

    /** 받은 값이 바뀔 때만 다시 만든다. 값이 없으면(예전 서버) 숫자를 지어내지 않고 모른다고 쓴다. */
    private void showParty(java.util.Optional<List<chiikawa.common.protocol.RunEntries.PartyMember>> members,
                           Map<String, chiikawa.common.model.Character> characters, String me) {
        var key = List.of(members, characters, me == null ? "" : me);
        if (key.equals(shownParty)) return;
        shownParty = key;
        party.getChildren().clear();
        if (members.isEmpty()) {
            var unknown = new Label("HP 정보 없음 (예전 서버)");
            unknown.getStyleClass().add("map-party-unknown");
            party.getChildren().add(unknown);
            return;
        }
        for (var member : members.get()) party.getChildren().add(partyRow(member, characters.get(member.nickname()),
                member.nickname().equals(me)));
    }

    private javafx.scene.layout.HBox partyRow(chiikawa.common.protocol.RunEntries.PartyMember member,
                                              chiikawa.common.model.Character character, boolean mine) {
        Node portrait;
        if (character != null && images.image(ImagePaths.character(character)).isPresent()) {
            portrait = images.character(character, PORTRAIT_SIZE);
        } else {
            // 그림이 없으면 28px 칸에 이름이 잘리지 않게 캐릭터(없으면 닉네임) 첫 글자를 쓴다.
            String name = character != null ? character.displayName() : member.nickname();
            var blank = new Label(name.substring(0, 1));
            blank.getStyleClass().addAll("image-fallback", "map-party-initial",
                    character != null ? "image-fallback-" + character.name().toLowerCase() : "image-fallback-monster");
            blank.setMinSize(PORTRAIT_SIZE, PORTRAIT_SIZE);
            blank.setMaxSize(PORTRAIT_SIZE, PORTRAIT_SIZE);
            blank.setAlignment(javafx.geometry.Pos.CENTER);
            portrait = blank;
        }
        String status = switch (member.state()) {
            case ACTIVE -> "";
            case DOWN -> " · 쓰러짐";
            case LEFT -> " · 연결 끊김";
        };
        var name = new Label(member.nickname() + (mine ? " (나)" : ""));
        name.getStyleClass().add("map-party-name");
        name.setMinWidth(0);
        var hp = new Label("HP " + member.hp() + "/" + member.maxHp() + status);
        hp.getStyleClass().add("map-party-hp");
        var bar = new javafx.scene.control.ProgressBar((double) member.hp() / member.maxHp());
        bar.setPrefSize(64, 8);
        bar.setMinWidth(40);
        bar.getStyleClass().add("hp-bar");
        var hpLine = new HBox(6, bar, hp);
        hpLine.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        var text = new VBox(1, name, hpLine);
        var row = new HBox(6, portrait, text);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        row.getStyleClass().addAll("map-party-row", "map-party-" + member.state().name().toLowerCase());
        String spoken = member.nickname() + (character == null ? "" : " (" + character.displayName() + ")")
                + " HP " + member.hp() + "/" + member.maxHp() + status;
        row.setAccessibleText(spoken);
        javafx.scene.control.Tooltip.install(row, new javafx.scene.control.Tooltip(spoken));
        return row;
    }

    private final class MapCanvas extends Pane {
        private MapLayout layout = new MapLayout(List.of(), List.of());
        private final List<Button> buttons = new ArrayList<>();
        private final List<Line> lines = new ArrayList<>();

        MapCanvas() { setMinSize(0, 0); setPrefSize(850, 500); }

        /** 투표한 사람별 칸 표시. 다시 그려도 같은 노드를 옮겨 붙여 GIF가 처음부터 다시 돌지 않는다. */
        private final Map<String, Marker> markers = new HashMap<>();
        private Map<String, chiikawa.common.model.Character> characters = Map.of();
        private boolean built;

        private record Marker(chiikawa.common.model.Character character, Node node) {}

        void setLayout(MapLayout layout, Map<String, chiikawa.common.model.Character> characters) {
            // 남은 시간·대화처럼 지도와 상관없는 갱신에는 칸을 다시 만들지 않는다(초점·모션 유지).
            if (built && layout.equals(this.layout) && characters.equals(this.characters)) return;
            String focused = null;
            var owner = getScene() == null ? null : getScene().getFocusOwner();
            for (int i = 0; i < buttons.size(); i++) {
                if (buttons.get(i) == owner) focused = this.layout.nodes().get(i).node().id();
            }
            this.layout = layout;
            this.characters = Map.copyOf(characters);
            built = true;
            getChildren().clear(); buttons.clear(); lines.clear();
            for (var edge : layout.edges()) {
                var line = new Line();
                line.getStyleClass().add("map-edge");
                lines.add(line); getChildren().add(line);
            }
            var voting = new java.util.HashSet<String>();
            Button refocus = null;
            for (var node : layout.nodes()) {
                var entry = node.node();
                var name = new Label(entry.id() + " · " + RunLogText.node(entry));
                name.setWrapText(true);
                name.setMaxWidth(160);
                var votes = new HBox(4);
                votes.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                votes.setMinHeight(MARKER_SIZE);
                votes.setMaxWidth(180);
                for (var voter : node.voters()) {
                    voting.add(voter);
                    votes.getChildren().add(marker(voter));
                }
                Shape symbol = switch (entry.kind()) {
                    case REST -> new Circle(7);
                    case UPGRADE -> new Polygon(0, -8, 8, 0, 0, 8, -8, 0);
                    case EVENT -> new Polygon(0, -7, 7, 0, 0, 7, -7, 0);
                    case MID_BOSS -> new Rectangle(18, 12);
                    case FINAL_BOSS -> new Polygon(0, -9, 9, -3, 6, 9, -6, 9, -9, -3);
                    default -> new Rectangle(12, 12);
                };
                symbol.getStyleClass().add("node-symbol");
                var content = new VBox(2, new HBox(6, symbol, name), votes);
                if (entry.kind() == chiikawa.common.model.NodeKind.REST) {
                    var hint = new Label(REST_HINT);
                    hint.getStyleClass().add("map-rest-hint");
                    content.getChildren().add(1, hint);
                    // 설명 줄이 늘어난 만큼 줄 사이를 없애 투표 표시와 함께 200×88 칸 안에 둔다.
                    content.setSpacing(0);
                }
                content.setPrefWidth(180);
                var button = new Button();
                button.setGraphic(content);
                button.setAccessibleText(entry.id() + " " + RunLogText.node(entry) + " " + node.state()
                        + " 투표 " + String.join(", ", node.voters()));
                button.getStyleClass().addAll("map-node", "node-" + entry.kind().name().toLowerCase(),
                        "map-" + node.state().name().toLowerCase());
                button.setDisable(node.state() != MapLayout.State.AVAILABLE);
                button.setOnAction(event -> session.vote(entry.id()));
                if (entry.id().equals(focused)) refocus = button;
                buttons.add(button); getChildren().add(button);
            }
            // 투표를 거둔 사람의 모션은 멈추고 버린다.
            markers.entrySet().removeIf(each -> {
                if (voting.contains(each.getKey())) return false;
                stop(each.getValue());
                return true;
            });
            if (refocus != null && !refocus.isDisabled()) refocus.requestFocus();
            requestLayout();
        }

        /** 고른 캐릭터의 대기 GIF. 없으면 정지 그림, 그림도 없으면 이름 글자로 보인다. */
        private Node marker(String nickname) {
            var character = characters.get(nickname);
            var kept = markers.get(nickname);
            if (kept != null && kept.character() == character) return kept.node();
            if (kept != null) stop(kept);
            Node node;
            if (character != null && (images.clip(CharacterMotion.IDLE.path(character)).isPresent()
                    || images.image(ImagePaths.character(character)).isPresent())) {
                var sprite = images.sprite(character, MARKER_SIZE);
                sprite.setAccessibleText(nickname + " (" + character.displayName() + ")");
                sprite.getStyleClass().add("map-voter-sprite");
                javafx.scene.control.Tooltip.install(sprite,
                        new javafx.scene.control.Tooltip(nickname + " · " + character.displayName()));
                node = sprite;
            } else {
                var label = new Label(nickname);
                label.getStyleClass().add("map-voters");
                label.setMinWidth(0);
                label.setTooltip(new javafx.scene.control.Tooltip(nickname));
                HBox.setHgrow(label, javafx.scene.layout.Priority.SOMETIMES);
                node = label;
            }
            markers.put(nickname, new Marker(character, node));
            return node;
        }

        private static void stop(Marker marker) {
            if (marker.node() instanceof CharacterSprite sprite) sprite.setActive(false);
        }

        /** 지도 화면을 떠날 때: 모든 모션을 멈추고 다음에 들어오면 처음부터 다시 만든다. */
        void release() {
            markers.values().forEach(MapCanvas::stop);
            markers.clear();
            getChildren().clear(); buttons.clear(); lines.clear();
            layout = new MapLayout(List.of(), List.of());
            built = false;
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
