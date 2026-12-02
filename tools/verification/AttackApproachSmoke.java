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
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import javax.imageio.ImageIO;

/**
 * 공격 다가가기 연출을 실제 전투 화면(BattlePane)에서 확인한다. 실행 classpath 맨 앞에 그림 폴더를 두면 그 그림을,
 * 없으면 대신 그림을 쓴다. 인자: 결과 폴더, 배율(기본 1).
 */
public final class AttackApproachSmoke {
    private static final CompletableFuture<Void> DONE = new CompletableFuture<>();
    private static final String M = BattleEntries.MONSTER_TARGET;
    private static Path output;
    private static double scale;
    private static GameSession session;
    private static BattlePane pane;
    private static StackPane holder;
    private static final List<String> passed = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        output = Path.of(args[0]); Files.createDirectories(output);
        scale = args.length > 1 ? Double.parseDouble(args[1]) : 1;
        Platform.startup(() -> checked(AttackApproachSmoke::start));
        try { DONE.get(60, TimeUnit.SECONDS); }
        finally { Platform.exit(); }
        passed.forEach(line -> System.out.println("PASS: " + line));
    }

    private static List<BattleEntries.BattlePlayerEntry> players() {
        var names = List.of("jy", "ts", "p3");
        return java.util.stream.IntStream.range(0, 3).mapToObj(i -> new BattleEntries.BattlePlayerEntry(
                names.get(i), Character.values()[i], 20, 30, 0, 0, 3, 5, 5, 0, "ALIVE")).toList();
    }

    private static void state(String turn, MonsterKind kind) {
        var monster = new BattleEntries.MonsterEntry("고블린", 20, 20, 0, 0, MonsterAction.PUNCH);
        session.accept(Message.battleState(1, turn, 60000, "ONGOING", monster, players(), kind));
    }

    private static void start() throws Exception {
        session = new GameSession(new Outbox() {
            public void connect(String host, int port, Message first) {}
            public void send(Message message) {}
            public void close() {}
        });
        session.accept(Message.welcome("jy"));
        state("jy", MonsterKind.GOBLIN);
        pane = new BattlePane(session, new ImageCatalog(), () -> {});
        holder = new StackPane(pane);
        holder.setPrefSize(1280, 720);
        // 실제 창처럼 판 전체에 배율을 걸어도 자리 계산이 맞는지 본다.
        holder.getTransforms().add(new javafx.scene.transform.Scale(scale, scale, 0, 0));
        var scene = new Scene(new javafx.scene.Group(holder), 1280 * scale, 720 * scale);
        GameWindow.View.addStyles(scene.getStylesheets());
        holder.resize(1280, 720);
        pane.refresh(); holder.applyCss(); holder.layout();
        var jy = pane.picture("jy");
        var monster = pane.picture(M);
        boolean animated = jy instanceof CharacterSprite s && s.clipMillis(CharacterMotion.ATTACK) > 0;
        Bounds homeJy = scene(jy), homeMonster = scene(monster);
        shot("battle-rest.png");

        // 1. 플레이어 -> 몬스터: 가는 동안은 대기, 도착하면 공격·맞음, 돌아오면 제자리 대기.
        session.accept(Message.battleLog("jy", "KONG", List.of(new EffectEntry(M, "DAMAGE", 5))));
        pane.refresh();
        require(pane.approachingCount() == 1, "player approach started");
        after(60, () -> {
            require(jy.getTranslateX() > 0, "player travels right");
            if (animated) {
                require(motion(jy) == CharacterMotion.IDLE, "no attack GIF while traveling");
                require(motion(monster) == CharacterMotion.IDLE, "no hit before arrival");
            }
        });
        after(AttackApproach.OUT_MS + 60, () -> {
            var now = scene(jy);
            double overlap = Math.min(homeJy.getWidth(), homeMonster.getWidth()) * AttackApproach.OVERLAP;
            near(now.getMaxX(), homeMonster.getMinX() + overlap, "player stands at monster's front edge");
            near(now.getMinY(), homeJy.getMinY(), "player stays on the ground line");
            if (animated) {
                require(motion(jy) == CharacterMotion.ATTACK, "attack GIF at arrival");
                require(motion(monster) == CharacterMotion.HIT, "monster hit at arrival");
            }
            shot("player-arrived.png");
            // 몸통 HP 막대·이름표는 제자리(막대 고정).
            require(pane.approachingCount() == 1, "still out");
            // 도착한 상태에서 화면을 다시 그려도(BATTLE_STATE) 움직임은 이어진다.
            state("ts", MonsterKind.GOBLIN); pane.refresh();
            require(pane.approachingCount() == 1 && jy.getTranslateX() > 0, "refresh keeps lunge");
        });
        after(AttackApproach.OUT_MS + AttackApproach.HOLD_MAX_MS + AttackApproach.BACK_MS + 120, () -> {
            require(jy.getTranslateX() == 0 && pane.approachingCount() == 0, "player returned");
            require(!jy.isMouseTransparent(), "clicks restored");
            if (animated) require(motion(jy) == CharacterMotion.IDLE, "player idle at rest");
            // 차례가 바뀌어 이름표 너비가 달라지면 칸 자리가 몇 px 바뀔 수 있으므로 이동값(0)으로 확인한다.
            passed.add("player->monster: idle while travelling, ATTACK+HIT at arrival, stands at front edge, refresh-safe, returns home (animated=" + animated + ")");
            monsterSingle(jy, monster, homeMonster, animated);
        });
    }

    private static void monsterSingle(Node jy, Node monster, Bounds homeMonster, boolean animated) {
        state(M, MonsterKind.GOBLIN); pane.refresh();
        holder.applyCss(); holder.layout();
        var ts = pane.picture("ts");
        Bounds homeTs = scene(ts);
        // 보호막에 모두 막힌 한 명 공격.
        session.accept(Message.battleLog(M, "PUNCH", List.of(new EffectEntry("ts", "BLOCKED", 8))));
        pane.refresh();
        require(pane.approachingCount() == 1, "monster approach started");
        after(AttackApproach.OUT_MS + 60, () -> {
            var now = scene(monster);
            double overlap = Math.min(homeTs.getWidth(), homeMonster.getWidth()) * AttackApproach.OVERLAP;
            near(now.getMinX(), homeTs.getMaxX() - overlap, "monster stands at ts's front edge");
            if (animated) require(motion(monster) == CharacterMotion.ATTACK, "monster attack at arrival");
            shot("monster-single.png");
        });
        after(AttackApproach.OUT_MS + AttackApproach.HOLD_MAX_MS + AttackApproach.BACK_MS + 120, () -> {
            require(monster.getTranslateX() == 0 && pane.approachingCount() == 0, "monster returned");
            if (animated) require(motion(monster) == CharacterMotion.IDLE, "monster idle at rest");
            passed.add("monster->player (fully shielded): stops at target front edge, returns and idles");
            monsterAll(monster, homeMonster);
        });
    }

    private static void monsterAll(Node monster, Bounds homeMonster) {
        holder.applyCss(); holder.layout();
        var p3 = pane.picture("p3");
        Bounds homeP3 = scene(p3);
        var effects = List.of(new EffectEntry("jy", "DAMAGE", 5), new EffectEntry("ts", "BLOCKED", 5),
                new EffectEntry("p3", "DAMAGE", 5));
        session.accept(Message.battleLog(M, "SWING", effects));
        pane.refresh();
        require(pane.approachingCount() == 1, "one approach for all-target attack");
        after(AttackApproach.OUT_MS + 60, () -> {
            double overlap = Math.min(homeP3.getWidth(), homeMonster.getWidth()) * AttackApproach.OVERLAP;
            near(scene(monster).getMinX(), homeP3.getMaxX() - overlap, "monster stops at the party's front (p3)");
            shot("monster-all.png");
        });
        after(AttackApproach.OUT_MS + AttackApproach.HOLD_MAX_MS + AttackApproach.BACK_MS + 120, () -> {
            require(monster.getTranslateX() == 0 && pane.approachingCount() == 0, "monster returned after all-attack");
            passed.add("monster all-target: single approach to group front edge");
            support();
        });
    }

    private static void support() {
        state("jy", MonsterKind.GOBLIN); pane.refresh();
        session.accept(Message.battleLog("jy", "CHEER", List.of(new EffectEntry("ts", "HEAL", 4))));
        session.accept(Message.battleLog(M, "HARDEN", List.of(new EffectEntry(M, "SHIELD", 8))));
        pane.refresh();
        require(pane.approachingCount() == 0, "support / shield actions stay put");
        require(pane.picture("jy").getTranslateX() == 0 && pane.picture(M).getTranslateX() == 0, "no movement");
        passed.add("support and monster shield actions: stationary");
        consecutive();
    }

    private static void consecutive() {
        var jy = pane.picture("jy");
        session.accept(Message.battleLog("jy", "KONG", List.of(new EffectEntry(M, "DAMAGE", 5))));
        pane.refresh();
        after(AttackApproach.OUT_MS + 100, () -> {
            double out = jy.getTranslateX();
            // 같은 공격자가 곧바로 또 공격: 지금 자리에서 다시 출발, 한 번만 움직인다.
            session.accept(Message.battleLog("jy", "KONG", List.of(new EffectEntry(M, "DAMAGE", 5))));
            session.accept(Message.battleLog("jy", "YAHA", List.of(new EffectEntry(M, "DAMAGE", 3))));
            pane.refresh();
            require(pane.approachingCount() == 1, "consecutive attacks share one lunge");
            require(Math.abs(jy.getTranslateX() - out) < 1, "restarts from current spot, no snap");
        });
        after(AttackApproach.OUT_MS + 100 + AttackApproach.OUT_MS + AttackApproach.HOLD_MAX_MS + AttackApproach.BACK_MS + 150, () -> {
            require(jy.getTranslateX() == 0 && pane.approachingCount() == 0, "no stuck after consecutive");
            passed.add("quick consecutive attacks: one lunge, restarts in place, ends at home");
            exitMidLunge();
        });
    }

    private static void exitMidLunge() {
        var jy = pane.picture("jy");
        session.accept(Message.battleLog("jy", "KONG", List.of(new EffectEntry(M, "DAMAGE", 5))));
        pane.refresh();
        after(80, () -> {
            require(jy.getTranslateX() > 0, "moving before exit");
            holder.getChildren().remove(pane); // 화면 전환(결과·지도 화면)
            require(jy.getTranslateX() == 0 && pane.approachingCount() == 0, "exit resets immediately");
            require(!jy.isMouseTransparent(), "exit restores clicks");
            holder.getChildren().add(pane);
            pane.refresh();
            require(pane.approachingCount() == 0, "no replay after re-entry");
        });
        after(500, () -> {
            require(jy.getTranslateX() == 0, "no late movement after exit");
            // 새 몬스터로 바뀌면 움직이던 옛 그림은 멈추고 제자리.
            state(M, MonsterKind.GOBLIN); pane.refresh();
            var old = pane.picture(M);
            session.accept(Message.battleLog(M, "PUNCH", List.of(new EffectEntry("jy", "DAMAGE", 8))));
            pane.refresh();
            after(80, () -> {
                state(M, MonsterKind.CHIMERA); pane.refresh();
                require(old.getTranslateX() == 0 && pane.approachingCount() == 0, "replaced sprite reset");
                passed.add("screen exit / re-entry / monster replacement: reset, no stuck or replay");
                fallback();
            });
        });
    }

    /** 몬스터 종류를 모르면(대신 그림) 그 그림으로도 다가간다. */
    private static void fallback() {
        var monster = new BattleEntries.MonsterEntry("큰괴물", 20, 20, 0, 0, MonsterAction.PUNCH);
        session.accept(Message.battleState(1, "jy", 60000, "ONGOING", monster, players()));
        pane.refresh();
        var jy = pane.picture("jy");
        session.accept(Message.battleLog("jy", "KONG", List.of()));
        pane.refresh();
        require(pane.approachingCount() == 1, "zero-damage approach against static monster picture");
        after(AttackApproach.OUT_MS + 40, () -> {
            require(jy.getTranslateX() > 0, "approached static picture");
            shot("fallback-arrived.png");
            // 종류 없는 몬스터의 정지 그림도 다시 그릴 때 같은 그림이라 움직임이 끊기지 않는다.
            var before = pane.picture(M);
            double out = jy.getTranslateX();
            pane.refresh();
            require(pane.picture(M) == before, "static monster picture kept across refresh");
            require(pane.approachingCount() == 1 && Math.abs(jy.getTranslateX() - out) < 1, "lunge survives refresh");
        });
        after(AttackApproach.OUT_MS + AttackApproach.HOLD_MAX_MS + AttackApproach.BACK_MS + 150, () -> {
            require(jy.getTranslateX() == 0 && pane.approachingCount() == 0, "fallback returned");
            passed.add("static monster picture (no kind) + zero damage: approaches, survives refresh, returns");
            finishingBlow();
        });
    }

    private static final double LUNGE_MAX = AttackApproach.OUT_MS + AttackApproach.HOLD_MAX_MS + AttackApproach.BACK_MS;

    /** 실제 창(GameWindow.View)에 붙인 새 세션. 메시지마다 View가 다시 그린다. */
    private static GameSession viewSession() {
        var viewed = new GameSession(new Outbox() {
            public void connect(String host, int port, Message first) {}
            public void send(Message message) {}
            public void close() {}
        });
        viewed.accept(Message.welcome("jy"));
        var view = new GameWindow.View(viewed, new ImageCatalog(), new GameAudio(), false);
        var scene = new Scene(view.root(), 1280, 720);
        GameWindow.View.addStyles(scene.getStylesheets());
        var monster = new BattleEntries.MonsterEntry("고블린", 20, 20, 0, 0, MonsterAction.PUNCH);
        viewed.accept(Message.battleState(1, "jy", 60000, "ONGOING", monster, players(), MonsterKind.GOBLIN));
        view.root().applyCss(); view.root().layout();
        viewRoot = view.root();
        currentView = view;
        return viewed;
    }

    private static javafx.scene.Parent viewRoot;
    private static GameWindow.View currentView;

    /** 그 화면이 지금 창에 붙어 있는지. View의 화면 목록을 읽기만 한다(시험용). */
    @SuppressWarnings("unchecked")
    private static boolean shown(ScreenState state) {
        try {
            var field = GameWindow.View.class.getDeclaredField("screens");
            field.setAccessible(true);
            var screens = (java.util.Map<ScreenState, GameWindow.Screen>) field.get(currentView);
            return screens.get(state).node().getScene() != null;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static void finishingAttack(GameSession viewed) {
        viewed.accept(Message.battleLog("jy", "BIG_HIT", List.of(new EffectEntry(M, "DAMAGE", 20))));
        var dead = new BattleEntries.MonsterEntry("고블린", 0, 20, 0, 0, MonsterAction.PUNCH);
        viewed.accept(Message.battleState(1, "jy", 60000, "VICTORY", dead, players(), MonsterKind.GOBLIN));
        viewed.accept(Message.battleEnd("VICTORY"));
        // 마지막 전투였다면 곧바로 판 결과(RUN_STATE)가 온다.
        viewed.accept(Message.runState(chiikawa.common.model.RunPhase.VICTORY, 5, "f5n1", List.of("f5n1"),
                List.of(), List.of(), List.of(), 0, 10));
    }

    /** 마지막 한 방: 서버 상태는 바로 결과로 바뀌고, 화면은 다가가기가 끝난 뒤에 결과로 넘어간다. */
    private static void finishingBlow() {
        var viewed = viewSession();
        var battle = find(viewRoot, BattlePane.class);
        require(battle != null && battle.getScene() != null, "view shows battle");
        finishingAttack(viewed);
        require(viewed.screen() == ScreenState.RESULT, "session state not delayed");
        require(viewed.takeSounds().isEmpty(), "result sounds already handed to audio (not delayed)");
        require(battle.getScene() != null && !shown(ScreenState.RESULT), "battle kept while lunging");
        require(battle.approachingCount() == 1, "finishing lunge running");
        after(AttackApproach.OUT_MS + 40, () -> require(battle.getScene() != null, "still battle at arrival"));
        after(LUNGE_MAX + 150, () -> {
            require(battle.getScene() == null && shown(ScreenState.RESULT), "result shown after lunge: scene=" + battle.getScene() + " lunges=" + battle.approachingCount() + " screen=" + viewed.screen());
            require(battle.approachingCount() == 0, "lunge finished");
            passed.add("View: finishing blow keeps battle until the lunge returns, then shows result; state/sounds immediate");
            noLungeAndAbrupt();
        });
    }

    private static void noLungeAndAbrupt() {
        // 다가가기가 없으면 기다리지 않는다.
        var quiet = viewSession();
        var quietBattle = find(viewRoot, BattlePane.class);
        quiet.accept(Message.runState(chiikawa.common.model.RunPhase.VICTORY, 5, "f5n1", List.of("f5n1"),
                List.of(), List.of(), List.of(), 0, 10));
        require(quietBattle.getScene() == null && shown(ScreenState.RESULT), "no lunge: immediate");
        // 기다리는 중에 끊기면 바로 접속 화면으로 가고, 남은 콜백이 화면을 다시 바꾸지 않는다.
        var abrupt = viewSession();
        var battle = find(viewRoot, BattlePane.class);
        finishingAttack(abrupt);
        require(battle.getScene() != null, "held before disconnect");
        after(80, () -> {
            abrupt.disconnected();
            require(abrupt.screen() == ScreenState.CONNECT, "disconnected");
            require(battle.getScene() == null && shown(ScreenState.CONNECT), "abrupt exit immediate");
            require(battle.approachingCount() == 0, "lunge cancelled on exit");
        });
        after(LUNGE_MAX + 200, () -> {
            require(shown(ScreenState.CONNECT) && !shown(ScreenState.RESULT),
                    "no stale callback after exit");
            passed.add("View: no lunge -> immediate; disconnect while held -> immediate, cancelled, no stale callback");
            DONE.complete(null);
        });
    }

    private static <T> T find(Node node, Class<T> type) {
        if (type.isInstance(node)) return type.cast(node);
        if (node instanceof javafx.scene.Parent parent) {
            for (var child : parent.getChildrenUnmodifiable()) {
                var found = find(child, type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static CharacterMotion motion(Node node) {
        return node instanceof CharacterSprite s ? s.motion() : null;
    }

    /** 그림 칸의 지금 자리(움직이는 값 포함). GIF가 칸 밖으로 나온 부분은 빼고 잰다. */
    private static Bounds scene(Node node) { return node.localToScene(node.getLayoutBounds()); }

    private static void near(double actual, double expected, String what) {
        // 배율 1에서 1px 이내(눈금 맞춤 여유 포함).
        if (Math.abs(actual - expected) > 1.5 * scale) throw new AssertionError(what + ": " + actual + " vs " + expected);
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

    private static void after(double ms, ThrowingRunnable action) {
        var pause = new PauseTransition(Duration.millis(ms));
        pause.setOnFinished(event -> checked(action)); pause.play();
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static void checked(ThrowingRunnable action) {
        try { action.run(); } catch (Throwable error) { DONE.completeExceptionally(error); }
    }
    interface ThrowingRunnable { void run() throws Exception; }
}
