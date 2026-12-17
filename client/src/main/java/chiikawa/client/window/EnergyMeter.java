package chiikawa.client.window;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Polygon;

/** Presentation only. Energy always comes from the latest server battle state. */
final class EnergyMeter extends VBox {
    private static final int BASE_ENERGY = 3;
    private static final int VISIBLE_BOLTS = 6;
    private static final int BOLTS_WITH_OVERFLOW = 4;
    private final Label caption = new Label();
    private final Label amount = new Label();
    private final HBox bolts = new HBox(3);
    private final Label overflow = new Label();
    private int shown = -1;

    EnergyMeter() {
        super(4);
        setAlignment(Pos.CENTER);
        getStyleClass().add("energy-meter");
        setMinWidth(108); setPrefWidth(108); setMaxWidth(108);
        setMaxHeight(USE_PREF_SIZE);
        caption.getStyleClass().add("energy-meter-caption");
        caption.setText("기력");
        amount.getStyleClass().add("energy-meter-amount");
        Tooltip.install(amount, new Tooltip("현재 기력 · 기본 기력은 3이며 추가 효과로 더 받을 수 있습니다"));
        bolts.setAlignment(Pos.CENTER);
        overflow.getStyleClass().add("energy-meter-overflow");
        getChildren().addAll(caption, bolts, amount);
        setEnergy(0);
    }

    void setEnergy(int energy) {
        int value = Math.max(0, energy);
        if (shown == value) return;
        shown = value;
        int bonus = Math.max(0, value - BASE_ENERGY);
        amount.setText(bonus > 0 ? Integer.toString(value) : value + " / " + BASE_ENERGY);
        amount.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("bonus"), bonus > 0);
        setAccessibleText("남은 기력 " + value + ", 기본 기력 " + BASE_ENERGY);
        bolts.getChildren().clear();
        int visible = value > VISIBLE_BOLTS ? BOLTS_WITH_OVERFLOW : Math.max(BASE_ENERGY, value);
        for (int i = 0; i < visible; i++) {
            bolts.getChildren().add(bolt(i < value));
        }
        if (value > visible) {
            overflow.setText("+" + (value - visible));
            bolts.getChildren().add(overflow);
        }
    }

    private static Polygon bolt(boolean active) {
        var bolt = new Polygon(8, 0, 1, 13, 6, 13, 3, 24, 14, 8, 9, 8);
        bolt.getStyleClass().add(active ? "energy-bolt-on" : "energy-bolt-off");
        bolt.setMouseTransparent(true);
        return bolt;
    }
}
