package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javax.imageio.ImageIO;

/**
 * 아군 대상 카드를 실제 전투 화면(BattlePane)에서 아군 그림을 눌러 고르는지 확인한다.
 * 마우스는 화면 좌표로 맨 위 노드를 찾아(그림 위) 누름을 보낸다. 인자: 결과 폴더.
 */
public final class DirectTargetSmoke {
    private static final CompletableFuture<Void> DONE = new CompletableFuture<>();
    private static final List<Message> sent = new ArrayList<>();
    private static final List<String> passed = new ArrayList<>();
    private static Path output;
    private static GameSession session;
    private static BattlePane pane;
    private static StackPane holder;
    private static Scene scene;
    private static int round = 1;

    public static void main(String[] args) throws Exception {
        output = Path.of(args.length > 0 ? args[0] : "build/direct-target-smoke");
        Files.createDirectories(output);
        Platform.startup(() -> checked(DirectTargetSmoke::run));
        try { DONE.get(60, TimeUnit.SECONDS); }
        finally { Platform.exit(); }
        passed.forEach(line -> System.out.println("PASS: " + line));
    }

    private static List<BattleEntries.BattlePlayerEntry> players(int count, String... states) {
        var names = List.of("jy", "ts", "p3");
        var list = new ArrayList<BattleEntries.BattlePlayerEntry>();
        for (int i = 0; i < count; i++) {
            String state = i < states.length ? states[i] : "ALIVE";
            list.add(new BattleEntries.BattlePlayerEntry(names.get(i), Character.values()[i],
                    "ALIVE".equals(state) ? 17 + i : 0, 30, 0, 0, 3, 5, 5, 0, state));
        }
        return list;
    }

    private static void state(String turn, List<BattleEntries.BattlePlayerEntry> players) {
        var monster = new BattleEntries.MonsterEntry("고블린", 20, 20, 0, 0, MonsterAction.PUNCH);
        session.accept(Message.battleState(round, turn, 60000 - round++, "ONGOING", monster, players, MonsterKind.GOBLIN));
    }

    private static void setup(double scale) {
        sent.clear();
        session = new GameSession(new Outbox() {
            public void connect(String host, int port, Message first) {}
            public void send(Message message) { sent.add(message); }
            public void close() {}
        });
        session.accept(Message.welcome("jy"));
        state("jy", players(3, "ALIVE", "ALIVE", "DOWN"));
        session.accept(Message.hand(List.of(new HandCard("c1", CardKind.GUARD), new HandCard("c2", CardKind.CHEER),
                new HandCard("c3", CardKind.BOOST))));
        pane = new BattlePane(session, new ImageCatalog(), () -> {});
        holder = new StackPane(pane);
        holder.setPrefSize(1280, 720);
        holder.getTransforms().add(new javafx.scene.transform.Scale(scale, scale, 0, 0));
        scene = new Scene(new javafx.scene.Group(holder), 1280 * scale, 720 * scale);
        GameWindow.View.addStyles(scene.getStylesheets());
        holder.resize(1280, 720);
        session.onChange(DirectTargetSmoke::redraw);
        redraw();
    }

    private static void redraw() { pane.refresh(); holder.applyCss(); holder.layout(); }

    private static void run() throws Exception {
        setup(1);
        var jyBox = box("jy");
        require(!jyBox.isFocusTraversable() && !jyBox.getStyleClass().contains("fighter-target"), "no target styling outside selection");
        click(pane.picture("ts"));
        require(sent.isEmpty() && session.targetSelection().isEmpty(), "clicking a fighter outside selection does nothing");
        click(pane.picture(BattleEntries.MONSTER_TARGET));
        require(sent.isEmpty(), "monster click sends nothing");
        passed.add("outside selection the stage stays non-targeting");

        // 마우스로 카드를 누르면 고르기가 열리고, 고를 수 있는 아군·고를 수 없는 아군이 구분된다.
        card("c1").fire();
        require(session.targetSelection().isPresent(), "selection opened");
        require(box("jy").getStyleClass().contains("fighter-target") && box("ts").getStyleClass().contains("fighter-target"), "alive allies highlighted");
        require(box("p3").getStyleClass().contains("fighter-target-off") && !box("p3").isFocusTraversable(), "down ally marked unavailable");
        require(tag("ts").contains("HP 18/30") && tag("ts").contains("보호막 6"), "tag shows HP and effect: " + tag("ts"));
        require(tag("p3").equals("선택 불가"), "down tag");
        require(card("c1").getStyleClass().contains("hand-card-selected"), "selected card marked");
        require(scene.getFocusOwner() == pane, "mouse-opened selection focuses pane for Esc/digits");
        shot("select-3p.png");
        passed.add("selection highlights eligible allies with HP+effect, marks down ally and selected card");

        click(pane.picture("p3"));
        require(sent.isEmpty() && session.targetSelection().isPresent(), "down ally click sends nothing");
        var oldTs = box("ts");
        state("jy", players(3, "ALIVE", "ALIVE", "DOWN")); // 같은 차례의 새 상태로 다시 그린다
        require(oldTs.getScene() == null && box("ts") != oldTs, "refresh rebuilt fighter");
        fireClick(oldTs);
        require(sent.isEmpty() && session.targetSelection().isPresent(), "old detached node cannot send");
        passed.add("down ally and stale detached node cannot send");

        click(pane.picture("ts"));
        require(sent.size() == 1 && isPlay(sent.get(0), "c1", "ts"), "portrait click sends PLAY c1 -> ts: " + sent);
        require(session.targetSelection().isEmpty(), "selection closes after confirm");
        passed.add("single click on ally portrait routes through GameSession.chooseTarget -> PLAY(card,target)");

        // 키보드: Esc 취소, 고를 수 없는 숫자 무시, 숫자로 고르기, 초점이 다시 그려도 유지, Enter로 고르기.
        sent.clear();
        card("c2").requestFocus();
        card("c2").fire();
        key(KeyCode.ESCAPE);
        require(session.targetSelection().isEmpty() && sent.isEmpty(), "Esc cancels without sending");
        require(focusKey().equals(HandPane.CARD_KEY + "c2"), "focus returns to card after cancel: " + focusKey());
        card("c2").fire();
        key(KeyCode.DIGIT3);
        require(sent.isEmpty() && session.targetSelection().isPresent(), "digit for down ally ignored");
        key(KeyCode.DIGIT2);
        require(sent.size() == 1 && isPlay(sent.get(0), "c2", "ts"), "digit 2 picks P2: " + sent);
        sent.clear();
        card("c3").fire();
        box("jy").requestFocus();
        state("jy", players(3, "ALIVE", "ALIVE", "DOWN"));
        require(focusKey().equals(BattlePane.TARGET_KEY + "jy") && scene.getFocusOwner() == box("jy"), "focus kept on ally across refresh");
        key(KeyCode.ENTER);
        require(sent.size() == 1 && isPlay(sent.get(0), "c3", "jy"), "Enter on focused ally picks self: " + sent);
        sent.clear();
        card("c1").fire();
        var fallback = (Button) find(pane, HandPane.TARGET_BUTTON_KEY + "ts");
        require(fallback != null && !fallback.isDisabled() && fallback.getText().contains("HP 18/30"), "fallback button with HP");
        require(((Button) find(pane, HandPane.TARGET_BUTTON_KEY + "p3")).isDisabled(), "fallback down button disabled");
        fallback.fire();
        require(sent.size() == 1 && isPlay(sent.get(0), "c1", "ts"), "fallback button sends");
        passed.add("keyboard: Esc cancel+focus return, digit pick, ineligible digit ignored, focus kept across refresh, Enter, fallback buttons");

        // 차례가 넘어가면(화면 다시 그리기 전이라도) 남은 칸으로 보낼 수 없다.
        sent.clear();
        card("c1").fire();
        var stale = box("ts");
        session.onChange(() -> {});
        state("ts", players(3, "ALIVE", "ALIVE", "DOWN"));
        fireClick(stale);
        require(sent.isEmpty() && session.targetSelection().isEmpty(), "stale turn cannot send");
        session.onChange(DirectTargetSmoke::redraw);
        redraw();
        require(!box("ts").getStyleClass().contains("fighter-target"), "highlight cleared after turn passes");
        passed.add("stale turn (before and after redraw) cannot send");

        // 연결이 끊겨도 보낼 수 없다.
        state("jy", players(3, "ALIVE", "ALIVE", "DOWN"));
        card("c1").fire();
        var beforeDisconnect = box("ts");
        session.disconnected();
        fireClick(beforeDisconnect);
        require(sent.isEmpty(), "disconnected cannot send");
        passed.add("disconnect cannot send");

        // 다가가기 중에도 고르기와 누름이 그대로 된다.
        setup(1);
        card("c1").fire();
        session.accept(Message.battleLog("ts", "KONG", List.of(new EffectEntry(BattleEntries.MONSTER_TARGET, "DAMAGE", 5))));
        require(pane.approachingCount() == 1 && session.targetSelection().isPresent(), "lunge runs with selection open");
        fireClick(box("jy"));
        require(sent.size() == 1 && isPlay(sent.get(0), "c1", "jy"), "click during lunge works");
        passed.add("attack lunge preserved with selection open");

        // 1·2명과 960×540 배율.
        for (int count = 1; count <= 2; count++) {
            setup(1);
            state("jy", players(count));
            card("c2").fire();
            require(session.targetSelection().orElseThrow().candidates().size() == count, count + "p candidates");
            for (var player : players(count)) require(box(player.nickname()).getStyleClass().contains("fighter-target"), count + "p highlight");
            shot("select-" + count + "p.png");
        }
        setup(0.75);
        card("c1").fire();
        var stageBounds = pane.getCenter().localToScene(pane.getCenter().getLayoutBounds());
        for (String name : List.of("jy", "ts", "p3")) {
            Bounds b = box(name).localToScene(box(name).getLayoutBounds());
            require(stageBounds.contains(b.getMinX(), b.getMinY()) && stageBounds.contains(b.getMaxX(), b.getMaxY()),
                    name + " box inside stage at 0.75: " + b + " in " + stageBounds);
        }
        click(pane.picture("ts"));
        require(sent.size() == 1 && isPlay(sent.get(0), "c1", "ts"), "click at 960x540 scale");
        card("c2").fire();
        shot("select-3p-960.png");
        passed.add("1p/2p highlight; 960x540 scale keeps boxes in stage and click hits portrait");
        DONE.complete(null);
    }

    private static boolean isPlay(Message message, String card, String target) {
        return message.type() == MessageType.PLAY && message.field(Message.CARD).orElse("").equals(card)
                && message.field(Message.TARGET).orElse("").equals(target);
    }

    private static StackPane box(String name) { return (StackPane) find(pane, BattlePane.TARGET_KEY + name, false); }
    private static Button card(String id) { return (Button) find(pane, HandPane.CARD_KEY + id); }
    private static String tag(String name) {
        return box(name).getChildren().stream().filter(n -> n instanceof javafx.scene.control.Label).map(n -> ((javafx.scene.control.Label) n).getText())
                .findFirst().orElse("");
    }
    private static String focusKey() {
        var owner = scene.getFocusOwner();
        return owner == null || !(owner.getUserData() instanceof String key) ? "" : key;
    }
    private static Node find(Node from, String key) { return find(from, key, true); }
    private static Node find(Node from, String key, boolean any) {
        if (key.equals(from.getUserData())) return from;
        if (from instanceof Parent parent) for (var child : parent.getChildrenUnmodifiable()) {
            var found = find(child, key, any);
            if (found != null) return found;
        }
        return null;
    }

    /** 노드 가운데를 화면 좌표로 정해, 그 자리의 맨 위 노드에 누름을 보낸다(그림이 가로채면 그 그림이 받는다). */
    private static void click(Node visible) {
        var b = visible.localToScene(visible.getLayoutBounds());
        var point = new Point2D(b.getCenterX(), b.getCenterY());
        var top = pick(scene.getRoot(), point);
        require(top != null, "nothing under point");
        if (System.getProperty("debugPick") != null) {
            var chain = new StringBuilder();
            for (Node n = top; n != null; n = n.getParent()) chain.append(n.getClass().getSimpleName()).append(n.getUserData() == null ? "" : "[" + n.getUserData() + "]").append(" < ");
            System.out.println("pick " + point + ": " + chain);
        }
        fireClick(top);
    }

    private static Node pick(Node node, Point2D scenePoint) {
        if (!node.isVisible() || node.isMouseTransparent()) return null;
        if (node instanceof Parent parent) {
            // 앞에 그려지는 것부터: viewOrder가 작을수록, 같으면 뒤에 붙은 자식일수록 위다.
            var children = new ArrayList<>(parent.getChildrenUnmodifiable());
            java.util.Collections.reverse(children);
            children.sort(Comparator.comparingDouble(Node::getViewOrder));
            for (var child : children) {
                var hit = pick(child, scenePoint);
                if (hit != null) return hit;
            }
            if (!parent.isPickOnBounds()) return null;
        }
        return node.contains(node.sceneToLocal(scenePoint)) ? node : null;
    }

    private static void fireClick(Node target) {
        Event.fireEvent(target, new MouseEvent(MouseEvent.MOUSE_CLICKED, 1, 1, 1, 1, MouseButton.PRIMARY, 1,
                false, false, false, false, false, false, false, false, false, true, null));
    }

    private static void key(KeyCode code) {
        var target = scene.getFocusOwner() != null ? scene.getFocusOwner() : pane;
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }

    private static void shot(String filename) throws Exception {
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
