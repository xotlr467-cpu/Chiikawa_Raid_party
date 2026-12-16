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
    private final double size;
    /** GIF 재생 배율. 전투 속도에 맞춰 다가가기와 같은 배율로 돌린다. */
    private double rate = 1;

    CharacterSprite(ImageCatalog images, chiikawa.common.model.MonsterKind kind, String name, double size) {
        this(images, null, images.monster(kind, name, size), name, size);
        monsterPath = "images/monster/" + kind.name() + "/";
        motion = null;
        // 첫 공격·맞음 때 화면이 멈춰 동작이 잘려 보이지 않게 미리 읽어 둔다.
        images.preload(monsterClip(CharacterMotion.ATTACK));
        images.preload(monsterClip(CharacterMotion.HIT));
        idle();
    }

    CharacterSprite(ImageCatalog images, Character character, double size) {
        this(images, character, images.character(character, size), character.displayName(), size);
        for (CharacterMotion each : CharacterMotion.values()) {
            if (each != CharacterMotion.IDLE) images.preload(each.path(character));
        }
        idle();
    }

    private CharacterSprite(ImageCatalog images, Character character, Node still, String name, double size) {
        this.images = images;
        this.character = character;
        this.still = still;
        this.size = size;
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
    boolean isActive() { return active; }
    double rate() { return rate; }

    /** 재생 중인 GIF와 앞으로 낼 GIF의 배율을 바꾼다. 0 이하는 무시한다. */
    void setRate(double rate) {
        if (!(rate > 0) || this.rate == rate) return;
        this.rate = rate;
        if (animation != null) animation.setRate(rate);
    }

    /** 그 동작 GIF 한 번의 길이(ms). 그림이 없으면 0이다. */
    double clipMillis(CharacterMotion requested) {
        var clip = monsterPath == null ? images.clip(requested.path(character)) : images.clip(monsterClip(requested));
        return clip.map(each -> each.frames().stream().mapToDouble(ImageCatalog.MotionFrame::delayMs).sum()).orElse(0.0);
    }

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

    private String monsterClip(CharacterMotion motion) {
        return monsterPath + motion.name().toLowerCase(java.util.Locale.ROOT) + ".gif";
    }

    private void start(CharacterMotion requested) {
        var clip = monsterPath == null ? images.clip(requested.path(character)) : images.clip(monsterClip(requested));
        var frames = clip.map(ImageCatalog.MotionClip::frames);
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
        place(clip.get());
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
        animation.setRate(rate);
        if (getScene() != null) animation.playFromStart();
    }

    private boolean mirrorAttack() {
        return "images/monster/GOBLIN/".equals(monsterPath);
    }

    /** 공격 전체에서 그림이 왼쪽으로 칸을 벗어나는 최대 거리. */
    double attackOverhang() {
        if (monsterPath == null) return 0;
        var idle = images.clip(monsterClip(CharacterMotion.IDLE)).map(ImageCatalog.MotionClip::box).orElse(null);
        return images.clip(monsterClip(CharacterMotion.ATTACK)).map(clip -> {
            var box = MotionPlacement.of(size, idle, clip.box());
            return Math.max(0, mirrorAttack() ? box.x() + box.width() - size : -box.x());
        }).orElse(0.0);
    }

    /**
     * 몬스터의 공격·맞음 GIF는 대기 GIF와 같은 배율·같은 원점으로 그린다. GIF마다 칸에 다시 꽉 채우면
     * 움직임이 큰 GIF일수록 몬스터가 작아지고 발 위치가 바뀌기 때문이다. 캐릭터는 지금처럼 GIF마다 칸에 맞춘다.
     */
    private void place(ImageCatalog.MotionClip clip) {
        MotionPlacement.Box reference = monsterPath == null ? null
                : images.clip(monsterClip(CharacterMotion.IDLE)).map(ImageCatalog.MotionClip::box).orElse(null);
        MotionPlacement placement = MotionPlacement.of(size, reference, clip.box());
        boolean mirror = mirrorAttack() && motion == CharacterMotion.ATTACK;
        picture.setScaleX(mirror ? -1 : 1);
        picture.setFitWidth(placement.width());
        picture.setFitHeight(placement.height());
        // StackPane은 그림을 칸 가운데에 두므로, 가운데에서 정한 자리까지의 차이만큼 옮긴다.
        double x = mirror ? size - placement.x() - placement.width() : placement.x();
        picture.setTranslateX(x - (size - placement.width()) / 2);
        // Anchor the idle pose's feet to the bottom of the portrait, retaining attack offsets.
        MotionPlacement base = MotionPlacement.fit(size, reference == null ? clip.box() : reference);
        double groundOffset = size - base.y() - base.height();
        picture.setTranslateY(placement.y() - (size - placement.height()) / 2 + groundOffset);
    }

    private void stop() {
        if (animation != null) {
            animation.stop(); animation.setOnFinished(null); animation = null;
        }
    }
}
