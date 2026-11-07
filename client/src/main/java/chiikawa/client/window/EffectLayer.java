package chiikawa.client.window;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/** Transient visual effects; never reads or changes game rules. */
public final class EffectLayer {
    private final List<Animation> running = new ArrayList<>();
    private final List<Runnable> cleanup = new ArrayList<>();

    public void clear() {
        running.forEach(Animation::stop);
        running.clear();
        cleanup.forEach(Runnable::run);
        cleanup.clear();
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
            running.add(animation);
            animation.play();
            if (change.kind() == StateChange.Kind.HP_DOWN) {
                var shake = new TranslateTransition(Duration.millis(55), target);
                shake.setFromX(-4);
                shake.setToX(4);
                shake.setAutoReverse(true);
                shake.setCycleCount(6);
                shake.setOnFinished(event -> target.setTranslateX(0));
                cleanup.add(() -> target.setTranslateX(0));
                running.add(shake);
                shake.play();
            }
        }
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
        running.add(flash);
        flash.play();
    }
}
