package chiikawa.client.window;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RunEntries.Vote;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.util.Duration;
import javax.imageio.ImageIO;

/**
 * 지도 칸 투표 표시 확인 (화면 없이 실제 GameWindow.View를 960×540으로 띄워 확인한다).
 * 인자: 결과 폴더, 모드(art|static|missing). art는 실제 그림 폴더를, static은 PNG만 있는 폴더를
 * 분류 경로 앞에 두고 실행하고, missing은 그림 없이 실행한다.
 * javac -encoding UTF-8 -cp "client/build/classes/java/main;common/build/classes/java/main;server/build/classes/java/main;<javafx jars>" -d build/verification tools/verification/MapVoteMotionSmoke.java
 */
public final class MapVoteMotionSmoke {
    private static final CompletableFuture<Void> DONE = new CompletableFuture<>();
    private static final List<Message> sent = new ArrayList<>();
    private static Path output;
    private static String mode;
    private static GameSession session;
    private static GameWindow.View view;
    private static Scene scene;
    private static List<String> floor1;
    private static final List<PlayerEntry> PLAYERS = List.of(
            new PlayerEntry("jy", Character.CHIIKAWA, true),
            new PlayerEntry("ts", Character.HACHIWARE, true),
            new PlayerEntry("모모모모모모모모모모모모", Character.USAGI, true));

    public static void main(String[] args) throws Exception {
        output = Path.of(args[0]);
        mode = args[1];
        Files.createDirectories(output);
        Platform.startup(() -> checked(MapVoteMotionSmoke::start));
        try { DONE.get(60, TimeUnit.SECONDS); }
        finally { Platform.exit(); }
    }

    private static void start() throws Exception {
        session = new GameSession(new Outbox() {
            public void connect(String host, int port, Message first) {}
            public void send(Message message) { sent.add(message); }
            public void close() {}
        });
        session.accept(Message.welcome("jy"));
        session.accept(Message.roomState("IN_GAME", PLAYERS));
        session.accept(Message.gameStart(PLAYERS));
        var map = chiikawa.server.run.RunMap.generate(new Random(7));
        floor1 = map.floor(1).stream().map(node -> node.id()).toList();
        require(floor1.size() >= 2, "floor 1 has branches: " + floor1);
        session.accept(map.toMessage());
        String a = floor1.get(0), b = floor1.get(1);
        vote(20000, List.of(new Vote("jy", a), new Vote("ts", a), new Vote(PLAYERS.get(2).nickname(), a)));
        view = new GameWindow.View(session, new ImageCatalog(), new GameAudio(), false);
        scene = new Scene(view.root(), 960, 540);
        GameWindow.View.addStyles(scene.getStylesheets());
        pulse();
        require(session.screen() == ScreenState.MAP, "map screen");

        // 1) 한 칸에 세 명: 표시 세 개, 칸 밖으로 넘치지 않음, 이름은 도움말·읽기 글자에 남음.
        var tile = tile(a);
        var markers = markers(tile);
        require(markers.size() == 3, "three markers on tile " + a + ": " + markers.size());
        require(tile.getAccessibleText().contains("jy") && tile.getAccessibleText().contains("ts"), "button accessible nicknames");
        require(tile.getAccessibleText().startsWith(a + " "), "node identity kept");
        expectKind(markers);
        for (var marker : markers) inside(marker, tile);
        for (var each : scene.getRoot().lookupAll(".map-node")) inside(each, ((javafx.scene.layout.Region) each.getParent()));
        snapshot("map-3voters-960x540-" + mode + ".png");
        var jyMarker = markers.get(0);

        after(400, () -> {
            Object frame = frame(jyMarker);
            // 2) 남은 시간·대화 같은 상관없는 갱신: 칸·표시 노드를 다시 만들지 않는다.
            var before = tile(a);
            vote(19000, session.run().votes());
            session.accept(Message.chatMessage("ts", "hello"));
            pulse();
            require(tile(a) == before, "tile not rebuilt on unrelated update");
            require(markers(tile(a)).get(0) == jyMarker, "marker kept on unrelated update");
            if (mode.equals("art")) require(((CharacterSprite) jyMarker).motion() == CharacterMotion.IDLE, "idle playing");
            after(300, () -> {
                if (mode.equals("art")) require(frame(jyMarker) != frame, "idle gif advanced without reset");
                // 3) 키보드: 칸에 초점 → 투표가 바뀌어 다시 그려도 같은 칸에 초점 유지, Space로 투표.
                tile(b).requestFocus();
                pulse();
                require(scene.getFocusOwner() == tile(b), "focus on " + b);
                vote(18000, List.of(new Vote("jy", a), new Vote("ts", b), new Vote(PLAYERS.get(2).nickname(), a)));
                pulse();
                require(scene.getFocusOwner() == tile(b), "focus restored on " + b);
                require(markers(tile(a)).get(0) == jyMarker, "jy marker survives vote change");
                require(markers(tile(a)).size() == 2 && markers(tile(b)).size() == 1, "2 + 1 voters after change");
                var tsMarker = markers(tile(b)).get(0);
                inside(tsMarker, tile(b));
                sent.clear();
                Event.fireEvent(tile(b), new KeyEvent(KeyEvent.KEY_PRESSED, " ", " ", KeyCode.SPACE, false, false, false, false));
                Event.fireEvent(tile(b), new KeyEvent(KeyEvent.KEY_RELEASED, " ", " ", KeyCode.SPACE, false, false, false, false));
                require(sent.size() == 1 && sent.get(0).type() == MessageType.VOTE
                        && sent.get(0).field(Message.NODE).orElse("").equals(b), "space key votes " + b + ": " + sent);
                snapshot("map-changed-960x540-" + mode + ".png");
                // 4) 투표 하나만: 1명 칸.
                vote(17000, List.of(new Vote("ts", b)));
                pulse();
                require(markers(tile(a)).isEmpty() && markers(tile(b)).get(0) == tsMarker, "single voter kept");
                if (mode.equals("art")) require(((CharacterSprite) jyMarker).motion() == null, "withdrawn marker stopped");
                // 5) 지도를 떠나면 모두 멈추고 비운다. 돌아오면 새로 만든다.
                var monster = new BattleEntries.MonsterEntry("고블린", 20, 20, 0, 0, MonsterAction.PUNCH);
                var fighters = PLAYERS.stream().map(p -> new BattleEntries.BattlePlayerEntry(p.nickname(), p.character(),
                        20, 30, 0, 0, 3, 5, 5, 0, "ALIVE")).toList();
                session.accept(Message.battleState(1, "jy", 60000, "ONGOING", monster, fighters));
                pulse();
                require(session.screen() == ScreenState.BATTLE, "battle screen");
                if (!mode.equals("missing")) require(((CharacterSprite) tsMarker).motion() == null, "left map: marker stopped");
                vote(20000, List.of(new Vote("ts", a)));
                pulse();
                require(session.screen() == ScreenState.MAP, "back on map");
                require(markers(tile(a)).size() == 1 && markers(tile(a)).get(0) != tsMarker, "rebuilt after return");
                System.out.println("PASS[" + mode + "]: markers=" + kind(markers(tile(a)).get(0))
                        + ", 3/2/1 voters, no overflow at 960x540, unrelated refresh keeps nodes"
                        + (mode.equals("art") ? " and idle frames advance" : "")
                        + ", focus kept + Space votes, withdrawn/leave stops animation, rebuild on return");
                DONE.complete(null);
            });
        });
    }

    private static void vote(long timeLeft, List<Vote> votes) {
        session.accept(Message.runState(RunPhase.VOTE, 0, "START", List.of(), floor1, votes, List.of(), timeLeft, 0));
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

    /** 칸 안의 두 번째 줄(투표 표시 줄)의 자식들. */
    private static List<Node> markers(Button tile) {
        var content = (javafx.scene.layout.VBox) tile.getGraphic();
        return List.copyOf(((javafx.scene.layout.HBox) content.getChildren().get(1)).getChildren());
    }

    private static String kind(Node marker) {
        if (marker instanceof CharacterSprite sprite) {
            // 재생 중이면 자식이 GIF 프레임 ImageView, 아니면 정지 그림 칸(StackPane)이다.
            return sprite.getChildren().getFirst() instanceof javafx.scene.image.ImageView view && view.getImage() != null
                    ? "idle-gif" : "static-art";
        }
        return "nickname-label";
    }

    private static void expectKind(List<Node> markers) {
        String want = switch (mode) { case "art" -> "idle-gif"; case "static" -> "static-art"; default -> "nickname-label"; };
        for (var marker : markers) require(kind(marker).equals(want), "marker kind " + kind(marker) + " != " + want);
        if (mode.equals("missing")) {
            require(((Label) markers.get(0)).getText().equals("jy"), "nickname readable");
            require(((Label) markers.get(0)).getTooltip().getText().equals("jy"), "nickname tooltip");
        } else {
            require(markers.get(0).getAccessibleText().contains("jy"), "marker accessible nickname");
        }
    }

    private static Object frame(Node marker) {
        if (marker instanceof CharacterSprite sprite && sprite.getChildren().getFirst() instanceof javafx.scene.image.ImageView view) {
            return view.getImage();
        }
        return null;
    }

    private static void inside(Node child, javafx.scene.layout.Region parent) {
        var c = child.localToScene(child.getLayoutBounds());
        var p = parent.localToScene(parent.getLayoutBounds());
        double eps = 0.5;
        require(c.getMinX() >= p.getMinX() - eps && c.getMinY() >= p.getMinY() - eps
                && c.getMaxX() <= p.getMaxX() + eps && c.getMaxY() <= p.getMaxY() + eps,
                "overflow: " + child + " " + c + " outside " + p);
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

    private static void after(int ms, ThrowingRunnable action) {
        var pause = new PauseTransition(Duration.millis(ms));
        pause.setOnFinished(event -> checked(action));
        pause.play();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void checked(ThrowingRunnable action) {
        try { action.run(); } catch (Throwable error) { DONE.completeExceptionally(error); }
    }

    interface ThrowingRunnable { void run() throws Exception; }
}
