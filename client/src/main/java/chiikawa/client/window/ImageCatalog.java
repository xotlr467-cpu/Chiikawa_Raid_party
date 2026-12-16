package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;

/**
 * 그림 읽기 (data-model 6번). 한 번 읽은 결과는 실패도 기억해 다시 읽지 않는다.
 * 그림이 없거나 읽지 못하면 이름 글자와 색 칸으로 대신 보여 준다(FR-025). 화면 스레드에서만 쓴다.
 * 단, 모션 GIF는 MotionLoader가 미리 읽기 작업 줄에서도 풀어 읽는다(첫 재생 때 화면이 멈추지 않게).
 */
public final class ImageCatalog {
    private final Map<String, Optional<Image>> loaded = new HashMap<>();
    /** GIF 미리 읽기 전용 작업 줄. 화면 스레드를 막지 않고, 게임을 끝낼 때 붙잡지 않는다. */
    private static final Executor PRELOAD = Executors.newSingleThreadExecutor(job -> {
        Thread thread = new Thread(job, "gif-preload");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });
    private final MotionLoader<MotionClip> motions = new MotionLoader<>(ImageCatalog::decode, PRELOAD);
    record MotionFrame(Image image, int delayMs) {}
    /** 투명 여백을 잘라 낸 프레임들과, 원래 판 안에서 잘라 낸 범위. 같은 판의 GIF끼리 크기·위치를 맞출 때 쓴다. */
    record MotionClip(List<MotionFrame> frames, MotionPlacement.Box box) {}

    CharacterSprite sprite(Character character, double size) {
        return new CharacterSprite(this, character, size);
    }

    Optional<List<MotionFrame>> motion(Character character, CharacterMotion motion) {
        return motion(motion.path(character));
    }

    CharacterSprite monsterSprite(chiikawa.common.model.MonsterKind kind, String name, double size) {
        return new CharacterSprite(this, kind, name, size);
    }

    Optional<List<MotionFrame>> motion(String resource) {
        return clip(resource).map(MotionClip::frames);
    }

    Optional<MotionClip> clip(String resource) {
        return motions.get(resource);
    }

    /** 곧 쓸 모션을 화면 밖에서 미리 풀어 읽는다. 첫 재생 때 화면이 멈추지 않게 한다. */
    void preload(String resource) {
        // macOS에서 첫 AWT 초기화를 작업 스레드가 맡으면 FX 스레드와 서로 기다릴 수 있다.
        // BufferedImage.createGraphics에 필요한 환경을 FX 스레드에서 먼저 초기화한다.
        java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment();
        motions.preload(resource);
    }

    /** GIF 한 개를 풀어 읽고 투명 여백을 잘라 낸다. 미리 읽기 작업 줄이나 화면 스레드에서 불린다. */
    private static Optional<MotionClip> decode(String path) {
        try (var input = ImageCatalog.class.getClassLoader().getResourceAsStream(path)) {
            if (input == null) return Optional.empty();
            GifClip clip = GifClip.read(input);
            // One union for the whole clip: trimming each frame separately would cause jitter.
            int left = clip.width(), top = clip.height(), right = -1, bottom = -1;
            for (var frame : clip.frames()) {
                for (int y = 0; y < clip.height(); y++) {
                    for (int x = 0; x < clip.width(); x++) {
                        if ((frame.argb()[y * clip.width() + x] >>> 24) == 0) continue;
                        left = Math.min(left, x); top = Math.min(top, y);
                        right = Math.max(right, x); bottom = Math.max(bottom, y);
                    }
                }
            }
            final int cropX = right < 0 ? 0 : left, cropY = right < 0 ? 0 : top;
            final int width = right < 0 ? clip.width() : right - left + 1;
            final int height = right < 0 ? clip.height() : bottom - top + 1;
            var frames = clip.frames().stream().map(frame -> {
                var image = new WritableImage(width, height);
                image.getPixelWriter().setPixels(0, 0, width, height,
                        PixelFormat.getIntArgbInstance(), frame.argb(), cropY * clip.width() + cropX, clip.width());
                return new MotionFrame(image, frame.delayMs());
            }).toList();
            return Optional.of(new MotionClip(frames,
                    new MotionPlacement.Box(clip.width(), clip.height(), cropX, cropY, width, height)));
        } catch (java.io.IOException | RuntimeException exception) {
            return Optional.empty();
        }
    }

    public Optional<Image> image(String path) {
        return loaded.computeIfAbsent(path, ImageCatalog::load);
    }

    public Node character(Character character, double size) {
        return view(ImagePaths.character(character), character.displayName(),
                "image-fallback-" + character.name().toLowerCase(), size, size);
    }

    public Node monster(String name, double size) {
        return view(ImagePaths.monster(), name, "image-fallback-monster", size, size);
    }

    public Node monster(chiikawa.common.model.MonsterKind kind, String name, double size) {
        return view(ImagePaths.monster(kind), name, "image-fallback-monster", size, size);
    }

    public Node card(CardKind kind, double width, double height) {
        Node node = view(ImagePaths.card(kind), kind.displayName(), "image-fallback-card", width, height);
        int tile = ImagePaths.tile(kind);
        if (tile >= 0 && node instanceof ImageView view) {
            double w = view.getImage().getWidth() / 5, h = view.getImage().getHeight() / 3;
            view.setViewport(new javafx.geometry.Rectangle2D(tile % 5 * w, tile / 5 * h, w, h));
        }
        return node;
    }

    private Node view(String path, String name, String fallbackStyle, double width, double height) {
        Optional<Image> image = image(path);
        if (image.isPresent()) {
            ImageView view = new ImageView(image.get());
            if (path.startsWith("images/characters/")) {
                Image source = image.get();
                int w = (int) source.getWidth(), h = (int) source.getHeight();
                int left = w, top = h, right = -1, bottom = -1;
                var pixels = source.getPixelReader();
                if (pixels != null) {
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            if ((pixels.getArgb(x, y) >>> 24) == 0) continue;
                            left = Math.min(left, x); top = Math.min(top, y);
                            right = Math.max(right, x); bottom = Math.max(bottom, y);
                        }
                    }
                    if (right >= 0) view.setViewport(new javafx.geometry.Rectangle2D(
                            left, top, right - left + 1, bottom - top + 1));
                }
            }
            view.setFitWidth(width);
            view.setFitHeight(height);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            if (path.startsWith("images/characters/")) {
                StackPane box = new StackPane(view);
                box.setMinSize(width, height);
                box.setPrefSize(width, height);
                box.setMaxSize(width, height);
                return box;
            }
            return view;
        }
        Label label = new Label(name);
        label.setWrapText(true);
        StackPane box = new StackPane(label);
        box.setAlignment(Pos.CENTER);
        box.setMinSize(width, height);
        box.setPrefSize(width, height);
        box.setMaxSize(width, height);
        box.getStyleClass().addAll("image-fallback", fallbackStyle);
        return box;
    }

    private static Optional<Image> load(String path) {
        URL url = ImageCatalog.class.getClassLoader().getResource(path);
        if (url == null && path.endsWith(".png")) {
            url = ImageCatalog.class.getClassLoader().getResource(path.substring(0, path.length() - 4) + ".jpg");
        }
        if (url == null) {
            return Optional.empty();
        }
        Image image = new Image(url.toExternalForm());
        return image.isError() ? Optional.empty() : Optional.of(image);
    }
}
