package chiikawa.client.window;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import javax.imageio.ImageIO;
import javax.imageio.IIOImage;
import javax.imageio.metadata.IIOMetadataNode;

/** Synthetic assets only, under build/. Run with fixture directory first in classpath. */
public final class CharacterMotionSmoke {
    private static final CompletableFuture<Void> DONE = new CompletableFuture<>();
    private static Path output;

    public static void main(String[] args) throws Exception {
        output = Path.of(args[0]); Files.createDirectories(output);
        for (var character : Character.values()) {
            for (var motion : CharacterMotion.values()) {
                if (character == Character.USAGI && motion == CharacterMotion.SUPPORT) continue;
                Path file = output.resolve(motion.path(character)); Files.createDirectories(file.getParent());
                gif(file);
            }
        }
        Platform.startup(() -> checked(CharacterMotionSmoke::start));
        try { DONE.get(30, TimeUnit.SECONDS); }
        finally { Platform.exit(); }
    }

    private static void start() throws Exception {
        var catalog = new ImageCatalog();
        var first = catalog.sprite(Character.CHIIKAWA, 100);
        var second = catalog.sprite(Character.CHIIKAWA, 100);
        var missing = catalog.sprite(Character.USAGI, 100);
        var row = new HBox(first, second, missing);
        new Scene(row, 400, 150);
        first.play(CharacterMotion.ATTACK);
        missing.play(CharacterMotion.SUPPORT);
        require(missing.motion() == CharacterMotion.IDLE, "missing support fallback");
        require(first.motion() == CharacterMotion.ATTACK && second.motion() == CharacterMotion.IDLE, "independent state");
        after(450, () -> {
            require(first.motion() == CharacterMotion.IDLE, "action completed one cycle");
            first.play(CharacterMotion.HIT);
            after(60, () -> {
                row.getChildren().remove(first);
                Image paused = ((ImageView) first.getChildren().getFirst()).getImage();
                after(400, () -> {
                    require(first.motion() == CharacterMotion.HIT, "detached action not completed");
                    require(((ImageView) first.getChildren().getFirst()).getImage() == paused, "detached frames paused");
                    row.getChildren().add(first);
                    after(400, () -> {
                        require(first.motion() == CharacterMotion.IDLE, "reattach resumes then idles");
                        first.setActive(false);
                        require(first.motion() == null, "down state static");
                        screenshots(catalog);
                        System.out.println("PASS: 14 fixtures, independent playback, one cycle, fallback, detach/resume, down state, lobby/battle/victory refresh");
                        DONE.complete(null);
                    });
                });
            });
        });
    }

    private static void screenshots(ImageCatalog catalog) throws Exception {
        var session = new GameSession(new Outbox() {
            public void connect(String host, int port, Message first) {}
            public void send(Message message) {}
            public void close() {}
        });
        session.accept(Message.welcome("jy"));
        session.accept(Message.roomState("WAITING", List.of(
                new PlayerEntry("jy", Character.CHIIKAWA, false),
                new PlayerEntry("ts", Character.HACHIWARE, false),
                new PlayerEntry("p3", Character.USAGI, false))));
        var lobby = new LobbyPane(session, catalog, () -> {});
        snapshot(lobby, "lobby.png");
        var monster = new BattleEntries.MonsterEntry("고블린", 20, 20, 0, 0, MonsterAction.PUNCH);
        var players = java.util.stream.IntStream.range(0, 3).mapToObj(i -> new BattleEntries.BattlePlayerEntry(
                List.of("jy", "ts", "p3").get(i), Character.values()[i], 20, 30, 0, 0, 3, 5, 5, 0, "ALIVE")).toList();
        session.accept(Message.battleState(1, "jy", 60000, "ONGOING", monster, players));
        var battle = new BattlePane(session, catalog, () -> {});
        snapshot(battle, "battle.png");
        session.accept(Message.battleLog("jy", "KONG+", List.of()));
        battle.refresh();
        require(session.takeMotions().isEmpty(), "motion consumed once");
        session.accept(Message.chatMessage("ts", "hello")); battle.refresh();
        var portraits = new VictoryPortraits(catalog);
        session.accept(Message.battleEnd("VICTORY"));
        portraits.refresh(session, true);
        var original = List.copyOf(portraits.getChildren());
        portraits.refresh(session, true);
        require(original.equals(portraits.getChildren()), "victory nodes retained on refresh");
        var result = new ResultPane(session, catalog, () -> {});
        session.accept(Message.runState(RunPhase.VICTORY, 5, "f5n1", List.of("f5n1"), List.of(), List.of(), List.of(), 0, 10));
        snapshot(result, "result.png");
    }

    private static void snapshot(GameWindow.Screen screen, String filename) throws Exception {
        var parent = (Parent) screen.node();
        var scene = new Scene(new StackPane(parent), 1280, 680);
        GameWindow.View.addStyles(scene.getStylesheets());
        screen.refresh(); scene.getRoot().applyCss(); scene.getRoot().layout();
        var image = scene.getRoot().snapshot(null, null);
        var png = new BufferedImage((int) image.getWidth(), (int) image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        int[] pixels = new int[png.getWidth() * png.getHeight()];
        image.getPixelReader().getPixels(0, 0, png.getWidth(), png.getHeight(), javafx.scene.image.PixelFormat.getIntArgbInstance(), pixels, 0, png.getWidth());
        png.setRGB(0, 0, png.getWidth(), png.getHeight(), pixels, 0, png.getWidth());
        ImageIO.write(png, "png", output.resolve(filename).toFile());
        ((StackPane) scene.getRoot()).getChildren().clear();
    }

    private static void gif(Path file) throws Exception {
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (var stream = ImageIO.createImageOutputStream(file.toFile())) {
            writer.setOutput(stream); writer.prepareWriteSequence(null);
            for (int i = 0; i < 3; i++) {
                var image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
                var graphics = image.createGraphics();
                graphics.setColor(List.of(java.awt.Color.RED, java.awt.Color.GREEN, java.awt.Color.BLUE).get(i));
                graphics.fillRect(0, 0, 8, 8); graphics.dispose();
                var metadata = writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(image), null);
                var tree = (IIOMetadataNode) metadata.getAsTree("javax_imageio_gif_image_1.0");
                var control = (IIOMetadataNode) tree.getElementsByTagName("GraphicControlExtension").item(0);
                control.setAttribute("delayTime", "10");
                metadata.setFromTree("javax_imageio_gif_image_1.0", tree);
                writer.writeToSequence(new IIOImage(image, null, metadata), null);
            }
            writer.endWriteSequence();
        } finally { writer.dispose(); }
    }

    private static void after(int ms, ThrowingRunnable action) {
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
