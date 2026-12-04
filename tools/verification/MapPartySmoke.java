package chiikawa.client.window;

import chiikawa.common.model.Character;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RunEntries.MemberState;
import chiikawa.common.protocol.RunEntries.PartyMember;
import chiikawa.common.protocol.RunEntries.Vote;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javax.imageio.ImageIO;

/**
 * 013 지도 옆 동료 HP와 휴식 칸 설명 확인. 화면 없이 실제 GameWindow.View를 960×540으로 띄운다.
 * 인자: 결과 폴더, 모드(art|static|missing) — MapVoteMotionSmoke와 같은 그림 폴더 규칙.
 */
public final class MapPartySmoke {
    private static final CompletableFuture<Void> DONE = new CompletableFuture<>();
    private static Path output;
    private static String mode;
    private static GameSession session;
    private static Scene scene;
    private static List<String> floor1;
    private static String rest;
    private static final String LONG = "모모모모모모모모모모모모";
    private static final List<PlayerEntry> PLAYERS = List.of(
            new PlayerEntry("jy", Character.CHIIKAWA, true),
            new PlayerEntry("ts", Character.HACHIWARE, true),
            new PlayerEntry(LONG, Character.USAGI, true));

    public static void main(String[] args) throws Exception {
        output = Path.of(args[0]);
        mode = args[1];
        Files.createDirectories(output);
        Platform.startup(() -> checked(MapPartySmoke::run));
        try { DONE.get(60, TimeUnit.SECONDS); }
        finally { Platform.exit(); }
    }

    private static void run() throws Exception {
        for (int players = 1; players <= 3; players++) start(players);
        System.out.println("PASS[" + mode + "]: portraits=" + portraitKind()
                + ", 1-3p party rows, HP text from RUN_STATE, LEFT/DOWN labels, old-server unknown, rest hint inside 200x88 with 3 markers,"
                + " side panel inside 960x540, focus + markers kept on HP change");
        DONE.complete(null);
    }

    private static void start(int count) throws Exception {
        var players = PLAYERS.subList(0, count);
        session = new GameSession(new Outbox() {
            public void connect(String host, int port, Message first) {}
            public void send(Message message) {}
            public void close() {}
        });
        session.accept(Message.welcome("jy"));
        session.accept(Message.roomState("IN_GAME", players));
        session.accept(Message.gameStart(players));
        chiikawa.server.run.RunMap map = null;
        for (int seed = 1; map == null; seed++) {
            var candidate = chiikawa.server.run.RunMap.generate(new Random(seed));
            boolean hasRest = candidate.nodes().stream().anyMatch(node -> node.kind() == NodeKind.REST);
            if (hasRest && candidate.floor(1).size() >= 2) map = candidate;
        }
        floor1 = map.floor(1).stream().map(node -> node.id()).toList();
        rest = map.nodes().stream().filter(node -> node.kind() == NodeKind.REST).findFirst().orElseThrow().id();
        session.accept(map.toMessage());

        // 1) 예전 서버(party 없음): 값을 지어내지 않고 모른다고 쓴다.
        session.accept(Message.runState(RunPhase.VOTE, 0, "START", List.of(), floor1, List.of(), List.of(), 20000, 0));
        var view = new GameWindow.View(session, new ImageCatalog(), new GameAudio(), false);
        scene = new Scene(view.root(), 960, 540);
        GameWindow.View.addStyles(scene.getStylesheets());
        pulse();
        require(session.screen() == ScreenState.MAP, "map screen");
        require(rows().isEmpty(), "no rows for old server");
        var unknown = (Label) scene.getRoot().lookup(".map-party-unknown");
        require(unknown != null && unknown.getText().equals("HP 정보 없음 (예전 서버)"), "unknown label");
        if (count == 3) snapshot("map-party-old-server-960x540-" + mode + ".png");

        // 2) 새 서버: 들어온 순서대로 초상화와 HP. 휴식 칸에 모두 투표.
        List<PartyMember> party = new java.util.ArrayList<>(List.of(
                new PartyMember("jy", 24, 30, MemberState.ACTIVE),
                new PartyMember("ts", 7, 28, MemberState.ACTIVE),
                new PartyMember(LONG, 12, 32, MemberState.LEFT)).subList(0, count));
        var votes = players.stream().map(p -> new Vote(p.nickname(), rest)).toList();
        state(19000, votes, party);
        var shown = rows();
        require(shown.size() == count, count + " rows: " + shown.size());
        for (int i = 0; i < count; i++) {
            var member = party.get(i);
            var row = shown.get(i);
            String text = texts(row);
            require(text.contains("HP " + member.hp() + "/" + member.maxHp()), "hp text " + text);
            require(row.getAccessibleText().startsWith(member.nickname()), "row order " + row.getAccessibleText());
            require(text.contains(member.nickname()), "nickname visible");
            inside(row, 960, 540);
            var portrait = row.getChildren().getFirst();
            require(portrait.getLayoutBounds().getWidth() <= 28.5 && portrait.getLayoutBounds().getHeight() <= 28.5, "portrait size");
        }
        require(texts(shown.getFirst()).contains("(나)"), "me marked");
        if (count == 3) require(texts(shown.get(2)).contains("연결 끊김") && shown.get(2).getStyleClass().contains("map-party-left"), "left shown");
        var restTile = tile(rest);
        var hint = (Label) restTile.lookup(".map-rest-hint");
        require(hint != null && hint.getText().equals("최대 HP의 30% 회복") && hint.isVisible(), "rest hint");
        inside(hint, restTile);
        var markers = markers(restTile);
        require(markers.size() == count, "markers on rest " + markers.size());
        for (var marker : markers) inside(marker, restTile);
        for (var node : scene.getRoot().lookupAll(".map-node")) inside(node, 960, 540);
        var side = (Region) scene.getRoot().lookup(".side-panel");
        inside(side, 960, 540);
        snapshot("map-party-" + count + "p-960x540-" + mode + ".png");

        // 3) HP만 바뀐 갱신: 칸·투표 표시는 그대로이고 초점도 남는다. 쓰러짐도 보인다.
        var focusTarget = tile(floor1.get(0));
        focusTarget.requestFocus();
        pulse();
        require(scene.getFocusOwner() == focusTarget, "focus set");
        var firstMarker = markers.getFirst();
        party.set(0, new PartyMember("jy", 0, 30, MemberState.DOWN));
        state(18000, votes, party);
        require(tile(floor1.get(0)) == focusTarget, "tile not rebuilt on HP change");
        require(scene.getFocusOwner() == focusTarget, "focus kept on HP change");
        require(markers(tile(rest)).getFirst() == firstMarker, "marker kept on HP change");
        require(texts(rows().getFirst()).contains("HP 0/30 · 쓰러짐"), "down shown");
        // 4) 같은 값이 다시 오면 줄을 다시 만들지 않는다.
        var keep = rows().getFirst();
        state(17000, votes, party);
        require(rows().getFirst() == keep, "rows kept on same party");
        if (count == 3) snapshot("map-party-down-960x540-" + mode + ".png");
    }

    private static String portraitKind() {
        var portrait = rows().getFirst().getChildren().getFirst();
        if (portrait instanceof javafx.scene.layout.StackPane box && box.getChildren().getFirst() instanceof javafx.scene.image.ImageView)
            return "png";
        return "fallback";
    }

    private static void state(long timeLeft, List<Vote> votes, List<PartyMember> party) {
        session.accept(Message.runState(RunPhase.VOTE, 0, "START", List.of(), floor1, votes, List.of(), timeLeft, 0, party));
        pulse();
    }

    private static List<HBox> rows() {
        return scene.getRoot().lookupAll(".map-party-row").stream().map(node -> (HBox) node).toList();
    }

    private static String texts(Node node) {
        var out = new StringBuilder();
        for (var label : node.lookupAll(".label")) out.append(((Label) label).getText()).append(' ');
        return out.toString();
    }

    private static void pulse() {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    private static Button tile(String id) {
        for (var node : scene.getRoot().lookupAll(".map-node")) {
            var button = (Button) node;
            if (button.getAccessibleText().startsWith(id + " ")) return button;
        }
        throw new AssertionError("no tile " + id);
    }

    /** 칸 안의 투표 표시 줄(마지막 줄)의 자식들. */
    private static List<Node> markers(Button tile) {
        var content = (VBox) tile.getGraphic();
        return List.copyOf(((HBox) content.getChildren().getLast()).getChildren());
    }

    private static void inside(Node child, Region parent) {
        var c = child.localToScene(child.getLayoutBounds());
        var p = parent.localToScene(parent.getLayoutBounds());
        double eps = 0.5;
        require(c.getMinX() >= p.getMinX() - eps && c.getMinY() >= p.getMinY() - eps
                && c.getMaxX() <= p.getMaxX() + eps && c.getMaxY() <= p.getMaxY() + eps,
                "overflow: " + child + " " + c + " outside " + p);
    }

    private static void inside(Node child, double width, double height) {
        var c = child.localToScene(child.getLayoutBounds());
        require(c.getMinX() >= -0.5 && c.getMinY() >= -0.5 && c.getMaxX() <= width + 0.5 && c.getMaxY() <= height + 0.5,
                "outside window: " + child + " " + c);
    }

    private static void snapshot(String filename) throws Exception {
        pulse();
        var image = scene.getRoot().snapshot(null, null);
        var png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        int[] pixels = new int[png.getWidth() * png.getHeight()];
        image.getPixelReader().getPixels(0, 0, png.getWidth(), png.getHeight(),
                javafx.scene.image.PixelFormat.getIntArgbInstance(), pixels, 0, png.getWidth());
        png.setRGB(0, 0, png.getWidth(), png.getHeight(), pixels, 0, png.getWidth());
        ImageIO.write(png, "png", output.resolve(filename).toFile());
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void checked(ThrowingRunnable action) {
        try { action.run(); } catch (Throwable error) { DONE.completeExceptionally(error); }
    }

    interface ThrowingRunnable { void run() throws Exception; }
}
