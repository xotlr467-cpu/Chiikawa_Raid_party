package chiikawa.client.window;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Polygon;

/** Presentation only. Energy always comes from the latest server battle state. */
final class EnergyMeter extends VBox {
    private final Label caption = new Label();
    private final Label amount = new Label();
    private final FlowPane bolts = new FlowPane(4, 5);
    private final ScrollPane scroll = new ScrollPane(bolts);
    private int shown = -1;

    EnergyMeter() {
        super(4);
        setAlignment(Pos.CENTER);
        getStyleClass().add("energy-meter");
        setMinWidth(86); setPrefWidth(86); setMaxWidth(86);
        setMaxHeight(USE_PREF_SIZE);
        caption.getStyleClass().add("energy-meter-caption");
        caption.setText("기력");
        amount.getStyleClass().add("energy-meter-amount");
        javafx.scene.control.Tooltip.install(amount,
                new javafx.scene.control.Tooltip("남은 기력 / 기본 기력 3 · 추가 효과로 3을 넘을 수 있습니다"));
        bolts.setPrefWrapLength(80);
        bolts.setAlignment(Pos.CENTER);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setMinHeight(32);
        scroll.setFocusTraversable(false);
        scroll.getStyleClass().add("energy-bolt-scroll");
        getChildren().addAll(caption, scroll, amount);
        setEnergy(0);
    }

    void setEnergy(int energy) {
        int value = Math.max(0, energy);
        if (shown == value) return;
        shown = value;
        double height = Math.min(100, Math.ceil(Math.max(3, value) / 3.0) * 33);
        scroll.setPrefHeight(height); scroll.setMaxHeight(height);
        amount.setText(value + " / 3");
        amount.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("bonus"), value > 3);
        setAccessibleText("남은 기력 " + value + ", 기본 기력 3");
        bolts.getChildren().clear();
        for (int i = 0; i < Math.max(3, value); i++) {
            var bolt = new Polygon(12, 0, 2, 15, 10, 15, 6, 28, 22, 10, 13, 10);
            bolt.getStyleClass().add(i < value ? "energy-bolt-on" : "energy-bolt-off");
            bolt.setMouseTransparent(true);
            bolts.getChildren().add(bolt);
        }
    }
}
