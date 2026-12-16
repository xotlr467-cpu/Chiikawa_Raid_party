package chiikawa.client.window;
import chiikawa.common.model.RunRegion;

import chiikawa.client.RunLogText;
import chiikawa.common.model.TeamOffer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.image.ImageView;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Scrollable map. Server options alone control which node buttons can be used. */
final class MapPane extends BorderPane implements GameWindow.Screen {
    private final GameSession session;
    private final ImageCatalog images;
    private final RunClock clock;
    private final Label position = new Label();
    private final Label myVote = new Label();
    private final ListView<String> logs = new ListView<>();
    private final VBox voters = new VBox(4);
    /** 013: 동료 초상화와 HP. 서버 RUN_STATE의 party 항목만 보여 준다. */
    private final VBox party = new VBox(4);
    private final Label relic = new Label();
    private Object shownParty;
    /** 휴식 칸 설명. 서버 규칙(최대 HP의 30%, 내림)과 같은 말이다. */
    static final String REST_HINT = "최대 HP의 30% 회복";
    private static final double PORTRAIT_SIZE = 28;
    private final MapCanvas canvas = new MapCanvas();
    private final javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(canvas);
    private int trackedFloor = -1;
    private static final double MARKER_SIZE = 34;
    private static final double TILE_WIDTH = 180;
    private static final double TILE_HEIGHT = 84;

    MapPane(GameSession session, ImageCatalog images, Runnable requestLeave) {
        this.session = session;
        this.images = images;
        canvas.showTerrain(images);
        clock = new RunClock(session);
        getStyleClass().add("trail-screen");
        setPadding(new Insets(16, 20, 12, 20));
        var title = new Label("토벌 작전 지도");
        title.getStyleClass().addAll("screen-title", "trail-signpost");
        var leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        position.getStyleClass().add("status-line");
        position.getStyleClass().add("trail-status-note");
        myVote.getStyleClass().add("trail-status-note");
        clock.getStyleClass().add("trail-clock-note");
        leave.setOnAction(event -> requestLeave.run());
        var legend = new Label("다음 갈림길을 눌러 투표하세요. 마감 전에는 표를 바꿀 수 있습니다.");
        legend.getStyleClass().add("subtitle");
        var status = new HBox(10, position, myVote, clock, leave);
        status.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        var header = new VBox(8, title, status, legend);
        header.getStyleClass().add("trail-heading");
        setTop(header);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setPannable(true);
        scroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        var mapFrame = new javafx.scene.layout.StackPane(scroll);
        mapFrame.setMinSize(0, 0);
        mapFrame.getStyleClass().add("trail-map-frame");
        setCenter(mapFrame);
        BorderPane.setMargin(mapFrame, new Insets(10, 12, 4, 0));
        logs.setPrefWidth(262);
        logs.setMinWidth(235);
        var partyTitle = new Label("동료 HP");
        partyTitle.getStyleClass().add("side-title");
        party.getStyleClass().add("map-party");
        var votesTitle = new Label("투표 현황");
        var logsTitle = new Label("판 기록 · 최근 10줄");
        votesTitle.getStyleClass().add("side-title");
        logsTitle.getStyleClass().add("side-title");
        relic.getStyleClass().add("trail-relic");
        relic.setWrapText(true);
        var side = new VBox(8, partyTitle, party, relic, votesTitle, voters, logsTitle, logs);
        side.getStyleClass().addAll("side-panel", "trail-sidebar");
        BorderPane.setMargin(side, new Insets(10, 0, 4, 0));
        if (images.image("backgrounds/raid_notebook.png").isPresent()) {
            setRight(new RaidNotebook(images, party, relic, voters, logs));
        } else {
            setRight(side);
        }
        var key = new HBox(12, legendChip("지나온 길", "trail-key-visited"),
                legendChip("현재 위치", "trail-key-current"), legendChip("투표 가능", "trail-key-next"));
        key.setAlignment(Pos.CENTER_LEFT);
        key.getStyleClass().add("trail-legend-strip");
        setBottom(key);
        if (getRight() instanceof RaidNotebook) {
            // Keep map instructions on the left so the notebook can use the full screen height.
            Node mapHeader = getTop();
            setTop(null);
            setBottom(null);
            setCenter(null);
            var mapArea = new BorderPane();
            mapArea.setTop(mapHeader);
            mapArea.setCenter(mapFrame);
            mapArea.setBottom(key);
            setCenter(mapArea);
        }
        // 지도를 떠나면 칸 안의 대기 모션을 멈추고 버린다. 다시 오면 새로 만든다.
        sceneProperty().addListener((observable, oldScene, scene) -> {
            if (scene == null) canvas.release();
        });
    }

    @Override public Node node() { return this; }

    private static Label legendChip(String text, String style) {
        var label = new Label(text);
        label.getStyleClass().addAll("trail-key", style);
        return label;
    }

    @Override public void refresh() {
        var run = session.run();
        // 018: 서버가 개인 DECK·상점으로 알려 준 내 잔액을 위치 옆에 둔다. 받은 적이 없으면 붙이지 않는다.
        position.setText("현재 위치 · " + (run.node().equals("START") ? "출발 전" : run.floor() + "층 " + run.node())
                + run.gold().map(gold -> " · 내 골드 " + gold).orElse(""));
        myVote.setText("내 투표 · " + run.voteOf(session.room().nickname()).orElse("미선택"));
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
        var activeRelic = run.relic();
        relic.setText(activeRelic.map(item -> item.title() + " · " + item.description()).orElse(""));
        relic.setVisible(activeRelic.isPresent());
        relic.setManaged(activeRelic.isPresent());
        canvas.setLayout(MapLayout.calculate(run.nodes(), run.edges(), run.node(), run.path(), run.options(), run.votes()),
                characters, run.path(), activeRelic.filter(item -> item == TeamOffer.RELIC_REST).isPresent());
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
        if (images.image("backgrounds/raid_notebook.png").isPresent()) name.setMaxWidth(210);
        var hp = new Label("HP " + member.hp() + "/" + member.maxHp() + status);
        hp.getStyleClass().add("map-party-hp");
        var bar = new javafx.scene.control.ProgressBar((double) member.hp() / member.maxHp());
        bar.setPrefSize(64, 8);
        bar.setMinWidth(40);
        bar.getStyleClass().add("hp-bar");
        var hpLine = new HBox(6, bar, hp);
        hpLine.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Node text = images.image("backgrounds/raid_notebook.png").isPresent()
                ? new HBox(12, name, hpLine) : new VBox(1, name, hpLine);
        var row = new HBox(6, portrait, text);
        if (images.image("backgrounds/raid_notebook.png").isPresent()) row.getChildren().remove(portrait);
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
        private final List<CubicCurve> lines = new ArrayList<>();
        private final List<Label> floors = new ArrayList<>();
        private final Pane board = new Pane();
        private final Region tint = new Region();

        MapCanvas() {
            setMinSize(0, 0);
            setPrefSize(850, 500);
            getStyleClass().add("trail-map");
            board.setManaged(false);
            board.setPickOnBounds(false);
        }

        void showTerrain(ImageCatalog images) {
            images.image("backgrounds/map_background.png")
                    .or(() -> images.image("backgrounds/meadow-v1.png")).ifPresent(terrain -> {
                var art = new ImageView(terrain);
                art.setPreserveRatio(true);
                Runnable fit = () -> {
                    double scale = Math.max(getWidth() / terrain.getWidth(), getHeight() / terrain.getHeight());
                    art.setFitWidth(terrain.getWidth() * scale);
                    art.setLayoutX((getWidth() - terrain.getWidth() * scale) / 2);
                    art.setLayoutY((getHeight() - terrain.getHeight() * scale) / 2);
                };
                widthProperty().addListener(observable -> fit.run());
                heightProperty().addListener(observable -> fit.run());
                art.setManaged(false);
                art.setMouseTransparent(true);
                art.setOpacity(0.88);
                getChildren().add(art);
            });
            tint.getStyleClass().add("trail-map-tint");
            tint.setManaged(false);
            tint.setMouseTransparent(true);
            getChildren().addAll(tint, board);
            var clip = new Rectangle();
            clip.widthProperty().bind(widthProperty());
            clip.heightProperty().bind(heightProperty());
            clip.setArcWidth(32);
            clip.setArcHeight(32);
            setClip(clip);
        }

        /** 투표한 사람별 칸 표시. 다시 그려도 같은 노드를 옮겨 붙여 GIF가 처음부터 다시 돌지 않는다. */
        private final Map<String, Marker> markers = new HashMap<>();
        private Map<String, chiikawa.common.model.Character> characters = Map.of();
        private List<String> path = List.of();
        private boolean extraRest;
        private boolean built;

        private record Marker(chiikawa.common.model.Character character, Node node) {}

        void setLayout(MapLayout layout, Map<String, chiikawa.common.model.Character> characters,
                       List<String> path, boolean extraRest) {
            // 남은 시간·대화처럼 지도와 상관없는 갱신에는 칸을 다시 만들지 않는다(초점·모션 유지).
            if (built && layout.equals(this.layout) && characters.equals(this.characters)
                    && path.equals(this.path) && extraRest == this.extraRest) return;
            String focused = null;
            var owner = getScene() == null ? null : getScene().getFocusOwner();
            for (int i = 0; i < buttons.size(); i++) {
                if (buttons.get(i) == owner) focused = this.layout.nodes().get(i).node().id();
            }
            this.layout = layout;
            this.characters = Map.copyOf(characters);
            this.path = List.copyOf(path);
            this.extraRest = extraRest;
            built = true;
            board.getChildren().clear(); buttons.clear(); lines.clear(); floors.clear();
            int top = layout.nodes().stream().mapToInt(n -> n.node().floor()).max().orElse(1);
            setMinHeight(top * 106);
            int current = session.run().floor();
            if (current != trackedFloor) {
                trackedFloor = current;
                scroll.setVvalue(Math.max(0, 1 - current / (double) Math.max(1, top - 1)));
            }
            for (int floor = 1; floor <= top; floor++) {
                var label = new Label(floor + "층\n" + RunRegion.at(floor).title());
                label.getStyleClass().add("trail-floor");
                label.setManaged(false);
                label.setMouseTransparent(true);
                floors.add(label);
            }
            board.getChildren().addAll(floors);
            for (var edge : layout.edges()) {
                var line = new CubicCurve();
                line.setMouseTransparent(true);
                line.getStyleClass().addAll("map-edge", routeStyle(edge));
                lines.add(line);
                board.getChildren().add(line);
            }
            var voting = new java.util.HashSet<String>();
            Button refocus = null;
            for (var node : layout.nodes()) {
                var entry = node.node();
                String shortName = entry.monster() == null ? entry.kind().displayName() : entry.monster().displayName();
                var name = new Label(entry.id() + " · " + shortName);
                name.getStyleClass().add("trail-name");
                var votes = new HBox(4);
                votes.setAlignment(Pos.CENTER);
                votes.setMinHeight(MARKER_SIZE);
                votes.setMaxWidth(TILE_WIDTH - 14);
                for (var voter : node.voters()) {
                    voting.add(voter);
                    votes.getChildren().add(marker(voter));
                }
                var symbol = new Label(switch (entry.kind()) {
                    case REST -> "♥";
                    case CHEST -> "★";
                    case UPGRADE -> "✦";
                    case EVENT -> "?";
                    case DECK_CAMP -> "✧";
                    case AMBUSH -> "!";
                    case SHOP -> "$";
                    case SPRING -> "≈";
                    case SHRINE -> "†";
                    case ACORN_NEST -> "●";
                    case SPORE_CAVE -> "♣";
                    case CHIMERA_LAIR -> "‼";
                    case TRAINING -> "↑";
                    case LIBRARY -> "▤";
                    case MYSTERY_BOX -> "▣";
                    case ELDER -> "☼";
                    case MID_BOSS -> "◆";
                    case FINAL_BOSS -> "♛";
                    case BATTLE -> "⚔";
                });
                symbol.getStyleClass().add("trail-glyph");
                symbol.setAlignment(Pos.CENTER);
                symbol.setMinSize(34, 34);
                var details = new VBox(1, name);
                if (entry.kind() == chiikawa.common.model.NodeKind.REST) {
                    var hint = new Label(extraRest ? "최대 HP의 40% 회복" : REST_HINT);
                    hint.getStyleClass().add("map-rest-hint");
                    details.getChildren().add(hint);
                }
                var badge = new HBox(7, symbol, details);
                badge.getStyleClass().add("trail-badge");
                badge.setAlignment(Pos.CENTER_LEFT);
                badge.setMaxWidth(Region.USE_PREF_SIZE);
                var content = new VBox(1, badge, votes);
                content.setAlignment(Pos.TOP_CENTER);
                var button = new Button();
                button.setManaged(false);
                button.setGraphic(content);
                button.setTooltip(new Tooltip(entry.id() + " · " + RunLogText.node(entry)));
                button.setAccessibleText(entry.id() + " " + RunLogText.node(entry) + " " + node.state()
                        + " 투표 " + String.join(", ", node.voters()));
                button.getStyleClass().addAll("map-node", "node-" + entry.kind().name().toLowerCase(),
                        "map-" + node.state().name().toLowerCase());
                button.setDisable(node.state() != MapLayout.State.AVAILABLE);
                button.setOnAction(event -> session.vote(entry.id()));
                if (entry.id().equals(focused)) refocus = button;
                buttons.add(button); board.getChildren().add(button);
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

        private String routeStyle(MapLayout.Edge edge) {
            int from = path.indexOf(edge.edge().from());
            if (from >= 0 && from + 1 < path.size() && path.get(from + 1).equals(edge.edge().to())) {
                return "trail-visited";
            }
            if (layout.node(edge.edge().from()).state() == MapLayout.State.CURRENT
                    && layout.node(edge.edge().to()).state() == MapLayout.State.AVAILABLE) {
                return "trail-next";
            }
            return "trail-later";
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
            board.getChildren().clear(); buttons.clear(); lines.clear(); floors.clear();
            layout = new MapLayout(List.of(), List.of());
            path = List.of();
            built = false;
        }

        private double x(MapLayout.Point point) { return point.x() * getWidth(); }
        private double y(MapLayout.Point point) { return 45 + point.y() * Math.max(0, getHeight() - 95); }

        @Override protected void layoutChildren() {
            tint.resize(getWidth(), getHeight());
            board.resize(getWidth(), getHeight());
            for (int i = 0; i < floors.size(); i++) {
                var label = floors.get(i);
                label.autosize();
                label.relocate(12, y(new MapLayout.Point(0, (floors.size() - 1 - i) / (double) Math.max(1, floors.size() - 1))) - label.getHeight() / 2);
            }
            for (int i = 0; i < lines.size(); i++) {
                var edge = layout.edges().get(i);
                var line = lines.get(i);
                double startY = y(edge.from()) - 35;
                double endY = y(edge.to()) + (layout.node(edge.edge().to()).voters().isEmpty() ? 3 : 29);
                double midY = (startY + endY) / 2;
                line.setStartX(x(edge.from())); line.setStartY(startY);
                line.setEndX(x(edge.to())); line.setEndY(endY);
                line.setControlX1(line.getStartX()); line.setControlY1(midY);
                line.setControlX2(line.getEndX()); line.setControlY2(midY);
            }
            for (int i = 0; i < buttons.size(); i++) {
                var point = layout.nodes().get(i).position();
                buttons.get(i).resizeRelocate(x(point) - TILE_WIDTH / 2, y(point) - TILE_HEIGHT / 2,
                        TILE_WIDTH, TILE_HEIGHT);
            }
        }
    }
}
