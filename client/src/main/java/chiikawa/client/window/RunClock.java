package chiikawa.client.window;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.control.Label;
import javafx.util.Duration;

/** Countdown only; expiration and phase changes remain server decisions. */
final class RunClock extends Label {
    private final GameSession session;
    private final Timeline timer;

    RunClock(GameSession session) {
        this.session = session;
        timer = new Timeline(new KeyFrame(Duration.millis(250), event -> refresh()));
        timer.setCycleCount(Timeline.INDEFINITE);
        sceneProperty().addListener((observable, before, after) -> {
            if (after == null) timer.stop(); else { refresh(); timer.play(); }
        });
    }

    void refresh() { setText("남은 시간 " + ((session.run().timeLeftMs() + 999) / 1000) + "초"); }
}
