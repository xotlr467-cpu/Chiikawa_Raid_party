package chiikawa.client.window;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.Message;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javax.imageio.ImageIO;

/**
 * 전투 화면의 차례 순서·몬스터 예고를 실제 BattlePane에서 확인한다. 1~3명 × 모두 공격·무작위 한 명·공격 안 함,
 * 전투 기록을 연 채로, 배율(인자 2, 기본 1 = 1280×720, 0.75 = 960×540)에서 잘리거나 겹치지 않는지 본다.
 * 실행 classpath 맨 앞에 그림 폴더를 두면 그 그림을, 없으면 대신 그림을 쓴다. 인자: 결과 폴더, 배율.
 */
public final class BattleReadabilitySmoke {
    private static final String M = BattleEntries.MONSTER_TARGET;
    private static List<String> NAMES = List.of("jy", "ts", "p3");
    private static final List<String> passed = new ArrayList<>();
    private static Path output;
    private static double scale;
    private static GameSession session;
    private static BattlePane pane;
    private static StackPane holder;

    public static void main(String[] args) throws Exception {
        output = Path.of(args[0]); Files.createDirectories(output);
        scale = args.length > 1 ? Double.parseDouble(args[1]) : 1;
        var done = new CompletableFuture<Void>();
        Platform.startup(() -> {
            try { run(); done.complete(null); } catch (Throwable error) { done.completeExceptionally(error); }
        });
        try { done.get(60, TimeUnit.SECONDS); }
        finally { Platform.exit(); }
        passed.forEach(line -> System.out.println("PASS: " + line));
    }

    private static List<BattleEntries.BattlePlayerEntry> players(int count, String downName) {
        return IntStream.range(0, count).mapToObj(i -> new BattleEntries.BattlePlayerEntry(NAMES.get(i),
                Character.values()[i], 20, 30, i == 1 ? 6 : 0, 0, 3, 5, 5, 0,
                NAMES.get(i).equals(downName) ? "DOWN" : "ALIVE")).toList();
    }

    private static void state(int count, String turn, MonsterAction action, int buff, String downName, String result) {
        var monster = new BattleEntries.MonsterEntry("고블린", 20, 30, 0, buff, action);
        session.accept(Message.battleState(2, turn, 60000, result, monster, players(count, downName), MonsterKind.GOBLIN));
    }

    private static void run() throws Exception {
        session = new GameSession(new Outbox() {
            public void connect(String host, int port, Message first) {}
            public void send(Message message) {}
            public void close() {}
        });
        session.accept(Message.welcome("jy"));
        state(3, "jy", MonsterAction.QUAKE, 0, null, "ONGOING");
        var images = new ImageCatalog();
        boolean pictures = images.image(ImagePaths.character(Character.CHIIKAWA)).isPresent();
        pane = new BattlePane(session, images, () -> {});
        holder = new StackPane(pane);
        holder.setPrefSize(1280, 720);
        holder.getTransforms().add(new javafx.scene.transform.Scale(scale, scale, 0, 0));
        var scene = new Scene(new javafx.scene.Group(holder), 1280 * scale, 720 * scale);
        GameWindow.View.addStyles(scene.getStylesheets());
        holder.resize(1280, 720);
        var logToggle = (ToggleButton) pane.lookupAll(".toggle-button").iterator().next();
        logToggle.setSelected(true); // 기록을 연 채로 가장 좁은 무대를 본다.

        for (int count = 1; count <= 3; count++) {
            for (var action : List.of(MonsterAction.QUAKE, MonsterAction.PUNCH, MonsterAction.CHARGE)) {
                int buff = action == MonsterAction.CHARGE ? 0 : 3;
                String turn = NAMES.get(count - 1);
                state(count, turn, action, buff, null, "ONGOING");
                draw();
                checkOrder(count, turn);
                checkIntent(action, count, buff);
                checkLayout(action + " x" + count);
                shot("battle-" + count + "-" + action.name().toLowerCase() + ".png");
            }
        }
        passed.add("1-3 players × AoE/single/utility: order, current highlight, intent text, markers, layout (pictures=" + pictures + ")");

        // 쓰러진 사람은 순서와 예고에서 빠지고, 몬스터 차례는 몬스터 칸이 빛난다.
        state(3, M, MonsterAction.SWING, 0, "ts", "ONGOING");
        draw();
        var slots = slots();
        require(slots.size() == 3, "down player dropped from order: " + slots.size());
        require(current().size() == 1 && slots.get(2) == current().get(0), "monster slot is current");
        require(markers().size() == 2, "down ally not warned");
        checkLayout("monster turn");
        shot("battle-monster-turn.png");
        passed.add("down ally excluded from order and AoE warning; monster turn highlighted");

        // 맞음·효과 숫자와 다가가기가 표시와 함께 돈다. 표시는 누름·초점을 가로채지 않는다.
        state(3, "jy", MonsterAction.QUAKE, 0, null, "ONGOING");
        draw();
        session.accept(Message.battleLog(M, "QUAKE", NAMES.stream().map(name -> new EffectEntry(name, "DAMAGE", 8)).toList()));
        state(3, "jy", MonsterAction.PUNCH, 0, null, "ONGOING");
        pane.refresh();
        require(markers().isEmpty(), "single-target intent removes AoE markers");
        state(3, "jy", MonsterAction.QUAKE, 0, null, "ONGOING");
        pane.refresh();
        for (var marker : markers()) {
            require(marker.isMouseTransparent() && !marker.isFocusTraversable(), "marker ignores input");
        }
        for (var slot : slots()) require(slot.isMouseTransparent(), "turn slot ignores input");
        var endTurn = (Button) pane.lookupAll(".primary-button").iterator().next();
        endTurn.requestFocus();
        pane.refresh();
        require(scene.getFocusOwner() == endTurn, "focus kept on end-turn after refresh");
        passed.add("markers/slots mouse-transparent, not focusable; hit refresh keeps focus");

        // 모두 공격 예고와 아군 대상 고르기가 겹쳐도 둘 다 보인다(대상 표가 있으면 예고는 그 위로 올라간다).
        session.accept(Message.hand(List.of(new BattleEntries.HandCard("c1", chiikawa.common.model.CardKind.GUARD))));
        state(3, "jy", MonsterAction.QUAKE, 2, "p3", "ONGOING");
        session.playCard("c1");
        require(session.targetSelection().isPresent(), "ally selection opened");
        draw();
        require(markers().size() == 2, "AoE markers during selection: " + markers().size());
        int tags = 0;
        for (var marker : markers()) {
            var box = marker.getParent();
            var m = local(marker, holder);
            require(m.getMinY() >= local(pane.getCenter(), holder).getMinY(), "marker inside arena during selection " + m);
            require(marker.isVisible() && marker.isMouseTransparent(), "marker visible, transparent during selection");
            for (var tag : ((javafx.scene.Parent) box).getChildrenUnmodifiable()) {
                if (!tag.getStyleClass().contains("target-tag") && !tag.getStyleClass().contains("target-tag-off")) continue;
                if (tag.getParent() != box) continue;
                tags++;
                var t = local(tag, holder);
                require(m.getMaxY() <= t.getMinY() + 0.5, "marker above target tag: " + m + " / " + t);
                require(tag.isVisible(), "target tag visible");
            }
        }
        checkLayout("AoE + selection");
        shot("battle-aoe-with-selection.png");
        passed.add("AoE warning + ally selection: markers visible above " + tags + " target tag(s), inside arena");
        session.cancelTarget();
        draw();

        // 가장 빽빽한 경우: 12글자 이름 셋, 기록 열림, 대상 고르기 중, 강화가 쌓인 각 예고.
        NAMES = List.of("가나다라마바사아자차카타", "하늘바다구름별빛달빛해", "abcdefghijkl");
        session.accept(Message.welcome(NAMES.get(0)));
        for (var action : List.of(MonsterAction.QUAKE, MonsterAction.PUNCH, MonsterAction.CHARGE, MonsterAction.ROAR)) {
            state(3, NAMES.get(0), action, 4, null, "ONGOING");
            session.playCard("c1");
            require(session.targetSelection().isPresent(), "selection with long names");
            draw();
            shot("battle-long-" + action.name().toLowerCase() + ".png");
            checkLayout("long names + selection " + action);
            System.out.println("slack " + action + ": " + (720 - local(pane.getBottom(), holder).getMaxY()));
            session.cancelTarget();
        }
        passed.add("12-char nicknames x3 + selection + logs: every intent fits, nothing clipped or truncated");
        NAMES = List.of("jy", "ts", "p3");
        session.accept(Message.welcome("jy"));
        state(3, "jy", MonsterAction.QUAKE, 0, null, "ONGOING");

        // 끝난 전투: 지금 차례도 예고도 없다.
        session.accept(Message.battleEnd("VICTORY"));
        pane.refresh();
        require(current().isEmpty(), "no current slot after end");
        require(markers().isEmpty(), "no markers after end");
        require(pane.lookupAll(".turn-order-over").size() == 1, "battle over shown");
        require(pane.lookupAll(".monster-intent").stream().noneMatch(Node::isVisible), "intent hidden after end");
        shot("battle-ended.png");
        passed.add("ended battle: no active turn, no intent, '전투 끝' shown");
    }

    private static void draw() {
        pane.refresh(); holder.applyCss(); holder.layout();
    }

    private static List<Node> slots() { return List.copyOf(pane.lookupAll(".turn-slot")); }
    private static List<Node> current() { return List.copyOf(pane.lookupAll(".turn-slot-current")); }
    private static List<Node> markers() { return List.copyOf(pane.lookupAll(".intent-warning")); }

    private static void checkOrder(int count, String turn) {
        var slots = slots();
        require(slots.size() == count + 1, "slots " + slots.size());
        require(current().size() == 1, "exactly one current");
        var text = ((Label) current().get(0).lookup(".turn-slot-name")).getText();
        require(text.startsWith("지금 ") && text.contains(turn), "current named: " + text);
        require(pane.lookupAll(".turn-slot-self").size() == 1, "self marked");
        require(slots.get(count).getStyleClass().contains("turn-slot-monster"), "monster last");
    }

    private static void checkIntent(MonsterAction action, int count, int buff) {
        var intent = (Label) pane.lookup(".monster-intent");
        String text = intent.getText();
        switch (action) {
            case QUAKE -> {
                require(text.contains("모두에게 피해 " + (8 + buff)), text);
                require(intent.getAccessibleText().contains("강화 " + buff), intent.getAccessibleText());
                require(markers().size() == count, "every ally warned: " + markers().size());
                for (var marker : markers()) require(((Label) marker).getText().equals("공격 예고 " + (8 + buff)), "marker text");
            }
            case PUNCH -> {
                require(text.contains("무작위 한 명에게 피해 " + (8 + buff)), text);
                for (String name : NAMES) require(!text.contains(name), "no nickname predicted");
                require(markers().isEmpty(), "no marker for random single target");
            }
            default -> {
                require(text.contains("공격 안 함"), text);
                require(markers().isEmpty(), "no marker for utility");
            }
        }
    }

    /** 판(1280×720) 좌표로 잰다: 머리줄·순서 줄·무대·손패가 판 안에 있고 서로 겹치지 않는다. */
    private static void checkLayout(String what) {
        var root = holder;
        Bounds board = new javafx.geometry.BoundingBox(0, 0, 1280, 720);
        var order = pane.lookup(".turn-order");
        var endTurn = pane.lookupAll(".primary-button").iterator().next();
        var leave = pane.lookupAll(".leave-button").iterator().next();
        var arena = pane.getCenter();
        var hand = pane.getBottom();
        var history = pane.getRight();
        require(history != null && history.isVisible(), what + ": logs open");
        for (var node : List.of(order, endTurn, leave, arena, hand, history)) {
            require(contains(board, local(node, root)), what + ": inside board " + node + " " + local(node, root));
        }
        require(local(order, root).getMaxY() <= local(arena, root).getMinY() + 0.5, what + ": order above arena");
        for (var marker : markers()) {
            var b = local(marker, root);
            require(b.getMinY() >= local(arena, root).getMinY(), what + ": marker not clipped above arena " + b);
            require(b.getMaxX() <= local(arena, root).getMaxX(), what + ": marker inside arena");
        }
        var intent = local(pane.lookup(".monster-intent"), root);
        require(contains(local(arena, root), intent), what + ": intent inside arena " + intent);
        var intentLabel = (Label) pane.lookup(".monster-intent");
        if (intentLabel.isVisible()) require(intentLabel.getHeight() + 0.5 >= intentLabel.prefHeight(intentLabel.getWidth()),
                what + ": intent not truncated");
        // 이름표가 순서 줄에 다 보인다(줄임표 없음).
        for (var slot : slots()) {
            var name = (Label) slot.lookup(".turn-slot-name");
            require(name.getWidth() + 0.5 >= name.prefWidth(-1), what + ": slot name not truncated " + name.getText());
        }
        require(((Region) order).getWidth() + 0.5 >= ((Region) order).prefWidth(-1), what + ": order fits");
    }

    private static Bounds local(Node node, Node root) {
        return root.sceneToLocal(node.localToScene(node.getLayoutBounds()));
    }

    private static boolean contains(Bounds outer, Bounds inner) {
        return inner.getMinX() >= outer.getMinX() - 0.5 && inner.getMinY() >= outer.getMinY() - 0.5
                && inner.getMaxX() <= outer.getMaxX() + 0.5 && inner.getMaxY() <= outer.getMaxY() + 0.5;
    }

    private static void shot(String filename) throws Exception {
        var image = holder.getScene().getRoot().snapshot(null, null);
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
}
