package chiikawa.client.window;

import chiikawa.common.model.Character;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.Node;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/** Each portrait owns its playback; decoded static frames alone are shared. FX thread only. */
final class CharacterSprite extends StackPane {
    private final ImageCatalog images;
    private final Character character;
    private final Node still;
    private final ImageView picture = new ImageView();
    private Timeline animation;
    private CharacterMotion motion;
    private boolean active = true;
    private String monsterPath;

    CharacterSprite(ImageCatalog images, chiikawa.common.model.MonsterKind kind, String name, double size) {
        this(images, null, images.monster(kind, name, size), name, size);
        monsterPath = "images/monster/" + kind.name() + "/";
        motion = null;
        idle();
    }

    CharacterSprite(ImageCatalog images, Character character, double size) {
        this(images, character, images.character(character, size), character.displayName(), size);
        idle();
    }

    private CharacterSprite(ImageCatalog images, Character character, Node still, String name, double size) {
        this.images = images;
        this.character = character;
        this.still = still;
        setMinSize(size, size); setPrefSize(size, size); setMaxSize(size, size);
        picture.setFitWidth(size); picture.setFitHeight(size);
        picture.setPreserveRatio(true); picture.setSmooth(true);
        setAccessibleText(name);
        sceneProperty().addListener((observable, oldScene, scene) -> {
            if (animation == null) return;
            if (scene == null) animation.pause();
            else animation.play();
        });
    }

    Character character() { return character; }
    CharacterMotion motion() { return motion; }

    void setActive(boolean active) {
        if (this.active == active) return;
        this.active = active;
        if (active) idle();
        else {
            stop(); motion = null;
            getChildren().setAll(still);
        }
    }

    void idle() {
        if (active && motion != CharacterMotion.IDLE) start(CharacterMotion.IDLE);
    }

    void play(CharacterMotion requested) {
        if (active) start(requested);
    }

    private void start(CharacterMotion requested) {
        var frames = monsterPath == null ? images.motion(character, requested)
                : images.motion(monsterPath + requested.name().toLowerCase(java.util.Locale.ROOT) + ".gif");
        if (frames.isEmpty() && requested != CharacterMotion.IDLE) {
            // A missing action must not restart an already playing idle.
            idle();
            return;
        }
        stop();
        motion = requested;
        if (frames.isEmpty()) {
            getChildren().setAll(still);
            return;
        }
        getChildren().setAll(picture);
        picture.setImage(frames.get().getFirst().image());
        animation = new Timeline();
        int elapsed = 0;
        for (var frame : frames.get()) {
            animation.getKeyFrames().add(new KeyFrame(Duration.millis(elapsed), event -> picture.setImage(frame.image())));
            elapsed += frame.delayMs();
        }
        animation.getKeyFrames().add(new KeyFrame(Duration.millis(elapsed)));
        animation.setCycleCount(requested == CharacterMotion.IDLE ? Animation.INDEFINITE : 1);
        if (requested != CharacterMotion.IDLE) animation.setOnFinished(event -> idle());
        if (getScene() != null) animation.playFromStart();
    }

    private void stop() {
        if (animation != null) {
            animation.stop(); animation.setOnFinished(null); animation = null;
        }
    }
}
