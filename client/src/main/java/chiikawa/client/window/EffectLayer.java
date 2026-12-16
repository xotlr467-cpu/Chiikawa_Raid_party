package chiikawa.client.window;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Bounds;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.util.Duration;

/**
 * Transient visual effects; never reads or changes game rules.
 * 효과 숫자는 다시 그릴 때마다 지우지만, 협동 콤보는 칸을 다시 만들어도 이어지도록 따로 둔 덮개 위에 그린다.
 * 모든 움직임에 전투 속도 배율을 건다.
 */
public final class EffectLayer {
    /** 협동 콤보 연출 시간(ms, 1배 기준): 튀어나오기, 머무르기, 사라지기. */
    static final double COMBO_POP_MS = 220;
    static final double COMBO_HOLD_MS = 900;
    static final double COMBO_FADE_MS = 380;
    static final double COMBO_TOTAL_MS = COMBO_POP_MS + COMBO_HOLD_MS + COMBO_FADE_MS;

    private final List<Animation> running = new ArrayList<>();
    private final List<Runnable> cleanup = new ArrayList<>();
    private final List<Animation> combos = new ArrayList<>();
    private final List<Runnable> comboCleanup = new ArrayList<>();
    private double rate = 1;

    public void clear() {
        running.forEach(Animation::stop);
        running.clear();
        cleanup.forEach(Runnable::run);
        cleanup.clear();
    }

    /** 협동 콤보 연출을 모두 멈추고 지운다(화면을 떠날 때·전투가 바뀔 때). */
    public void clearCombos() {
        combos.forEach(Animation::stop);
        combos.clear();
        comboCleanup.forEach(Runnable::run);
        comboCleanup.clear();
    }

    double rate() { return rate; }
    int comboCount() { return combos.size(); }

    /** 재생 중인 효과와 앞으로 낼 효과의 배율. */
    public void setRate(double rate) {
        if (!(rate > 0)) return;
        this.rate = rate;
        running.forEach(animation -> animation.setRate(rate));
        combos.forEach(animation -> animation.setRate(rate));
    }

    public void show(List<StateChange> changes, Map<String, StackPane> targets, Node endTurn) {
        clear();
        for (var change : changes) {
            var target = targets.get(change.target());
            if (target == null) continue;
            if (change.kind() == StateChange.Kind.MY_TURN) {
                glow(target);
                glow(endTurn);
                continue;
            }
            String sign = change.kind() == StateChange.Kind.HP_DOWN ? "-" : "+";
            var number = new Label(sign + change.amount());
            number.getStyleClass().addAll("battle-effect", "effect-" + change.kind().name().toLowerCase());
            number.setMouseTransparent(true);
            target.getChildren().add(number);
            cleanup.add(() -> target.getChildren().remove(number));
            var rise = new TranslateTransition(Duration.millis(800), number);
            rise.setFromY(0);
            rise.setToY(-45);
            var fade = new FadeTransition(Duration.millis(800), number);
            fade.setFromValue(1);
            fade.setToValue(0);
            var animation = new ParallelTransition(rise, fade);
            animation.setOnFinished(event -> target.getChildren().remove(number));
            start(running, animation);
            if (change.kind() == StateChange.Kind.HP_DOWN) {
                var shake = new TranslateTransition(Duration.millis(55), target);
                shake.setFromX(-4);
                shake.setToX(4);
                shake.setAutoReverse(true);
                shake.setCycleCount(6);
                shake.setOnFinished(event -> target.setTranslateX(0));
                cleanup.add(() -> target.setTranslateX(0));
                start(running, shake);
            }
        }
    }

    /**
     * 협동 콤보 한 번. 덮개 위쪽 가운데에 띠를 띄우고, 강화를 준 사람에서 연타를 쓴 사람으로 빛줄기를 잇고,
     * 맞은 자리(hit)에 고리를 퍼뜨린다. 자리를 모르면 그 부분만 뺀다. 누름·초점은 가로채지 않는다.
     *
     * @param giver   강화를 준 사람 그림의 덮개 좌표 자리(없으면 null)
     * @param striker 연타를 쓴 사람 그림의 자리(없으면 null)
     * @param hit     맞은 몬스터 그림의 자리(없으면 null)
     */
    void combo(Pane overlay, CoopCombo.Burst burst, Bounds giver, Bounds striker, Bounds hit) {
        var parts = new ArrayList<Node>();
        var banner = new Label(burst.text() + " · 강화 +" + burst.bonus());
        banner.getStyleClass().add("combo-banner");
        banner.setStyle("-fx-background-color: linear-gradient(to right, #ffb347, #ff6f91); -fx-text-fill: white;"
                + " -fx-font-size: 22px; -fx-font-weight: bold; -fx-padding: 6 18 6 18; -fx-background-radius: 18;"
                + " -fx-border-color: white; -fx-border-width: 2; -fx-border-radius: 18;"
                + " -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 8, 0.2, 0, 2);");
        banner.setAccessibleRole(AccessibleRole.TEXT);
        banner.setAccessibleText(burst.accessibleText());
        banner.setManaged(false);
        banner.setOpacity(0);
        parts.add(banner);
        var timeline = new Timeline();
        double pop = COMBO_POP_MS, hold = pop + COMBO_HOLD_MS, end = COMBO_TOTAL_MS;
        timeline.getKeyFrames().addAll(
                new KeyFrame(Duration.ZERO, new KeyValue(banner.opacityProperty(), 0),
                        new KeyValue(banner.scaleXProperty(), 0.6), new KeyValue(banner.scaleYProperty(), 0.6)),
                new KeyFrame(Duration.millis(pop), new KeyValue(banner.opacityProperty(), 1),
                        new KeyValue(banner.scaleXProperty(), 1.12, Interpolator.EASE_OUT),
                        new KeyValue(banner.scaleYProperty(), 1.12, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.millis(pop + 120), new KeyValue(banner.scaleXProperty(), 1),
                        new KeyValue(banner.scaleYProperty(), 1)),
                new KeyFrame(Duration.millis(hold), new KeyValue(banner.opacityProperty(), 1)),
                new KeyFrame(Duration.millis(end), new KeyValue(banner.opacityProperty(), 0)));
        if (giver != null && striker != null) {
            var link = new Line(giver.getCenterX(), giver.getCenterY(), striker.getCenterX(), striker.getCenterY());
            link.setStyle("-fx-stroke: #ffd166; -fx-stroke-width: 5; -fx-stroke-line-cap: round;"
                    + " -fx-stroke-dash-array: 12 8;");
            link.setManaged(false);
            link.setOpacity(0);
            parts.add(link);
            timeline.getKeyFrames().addAll(
                    new KeyFrame(Duration.ZERO, new KeyValue(link.opacityProperty(), 0),
                            new KeyValue(link.strokeDashOffsetProperty(), 40)),
                    new KeyFrame(Duration.millis(pop), new KeyValue(link.opacityProperty(), 0.95)),
                    new KeyFrame(Duration.millis(hold), new KeyValue(link.opacityProperty(), 0.6),
                            new KeyValue(link.strokeDashOffsetProperty(), 0)),
                    new KeyFrame(Duration.millis(end), new KeyValue(link.opacityProperty(), 0)));
        }
        var spot = hit != null ? hit : striker;
        if (spot != null) {
            var ring = new Circle(spot.getCenterX(), spot.getCenterY(), 10);
            ring.setStyle("-fx-fill: transparent; -fx-stroke: #ff6f91; -fx-stroke-width: 6;");
            ring.setManaged(false);
            ring.setOpacity(0);
            parts.add(ring);
            double radius = Math.max(40, Math.min(spot.getWidth(), spot.getHeight()) * 0.6);
            timeline.getKeyFrames().addAll(
                    new KeyFrame(Duration.ZERO, new KeyValue(ring.opacityProperty(), 1),
                            new KeyValue(ring.radiusProperty(), 10)),
                    new KeyFrame(Duration.millis(pop + COMBO_HOLD_MS / 2),
                            new KeyValue(ring.opacityProperty(), 0, Interpolator.EASE_IN),
                            new KeyValue(ring.radiusProperty(), radius, Interpolator.EASE_OUT)));
        }
        parts.forEach(part -> {
            part.setMouseTransparent(true);
            part.setFocusTraversable(false);
        });
        overlay.getChildren().addAll(parts);
        // 글자 크기가 정해진 뒤 위쪽 가운데에 둔다. 덮개 너비가 바뀌어도 따라간다.
        Runnable place = () -> {
            if (banner.getScene() != null) banner.applyCss();
            banner.autosize();
            banner.relocate(Math.max(0, (overlay.getWidth() - banner.getWidth()) / 2), 14);
        };
        javafx.beans.InvalidationListener follow = observable -> place.run();
        banner.widthProperty().addListener(follow);
        overlay.widthProperty().addListener(follow);
        place.run();
        Runnable remove = () -> {
            overlay.widthProperty().removeListener(follow);
            overlay.getChildren().removeAll(parts);
        };
        comboCleanup.add(remove);
        timeline.setOnFinished(event -> {
            remove.run();
            combos.remove(timeline);
            comboCleanup.remove(remove);
        });
        start(combos, timeline);
    }

    private void glow(Node node) {
        node.getStyleClass().add("turn-flash");
        cleanup.add(() -> { node.getStyleClass().remove("turn-flash"); node.setOpacity(1); });
        var flash = new FadeTransition(Duration.millis(180), node);
        flash.setFromValue(1);
        flash.setToValue(0.55);
        flash.setAutoReverse(true);
        flash.setCycleCount(4);
        flash.setOnFinished(event -> { node.getStyleClass().remove("turn-flash"); node.setOpacity(1); });
        start(running, flash);
    }

    private void start(List<Animation> list, Animation animation) {
        animation.setRate(rate);
        list.add(animation);
        animation.play();
    }
}
