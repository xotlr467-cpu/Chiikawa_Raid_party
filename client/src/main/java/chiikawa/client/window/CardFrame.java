package chiikawa.client.window;

import chiikawa.common.model.CardRarity;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

/**
 * 전투 손패와 보상 카드가 함께 쓰는 소장용 카드 틀.
 * 겉모양(이중 테두리, 모서리 장식, 기력 보석, 설명 칸)만 꾸미고 클릭·접근성·크기는 부르는 쪽이 정한다.
 * 장식은 번들 글꼴의 특수기호 대신 도형과 CSS(window/cards.css)로 그린다.
 */
final class CardFrame {
    /** cards.css의 .art-card 안쪽 여백(위아래 8, 좌우 10)과 같아야 모서리 장식이 틀 위에 놓인다. */
    static final double PAD_X = 10;
    static final double PAD_Y = 8;

    private CardFrame() {}

    /** 원형 기력 보석. 숫자만 보이고 읽기는 버튼의 접근성 문장이 맡는다. */
    static Label costGem(int cost) {
        var gem = new Label(Integer.toString(cost));
        gem.getStyleClass().addAll("hand-card-cost", "art-card-gem");
        gem.setMouseTransparent(true);
        return gem;
    }

    /**
     * 설명을 아래쪽 분리된 칸에 담는다. 좁은 카드에서 긴 효과가 잘리지 않게
     * 글자 수로 줄 수를 어림해 글씨를 한두 단계 줄인다(인라인 글씨 크기가 있으면 그대로 둔다).
     */
    static VBox textPanel(Label description, double width, double height) {
        description.setWrapText(true);
        description.setMinHeight(Region.USE_PREF_SIZE);
        description.setAlignment(Pos.CENTER);
        description.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        double inner = width - 8;
        description.setPrefWidth(inner);
        description.setMaxWidth(inner);
        if (description.getStyle() == null || description.getStyle().isBlank()) {
            String text = description.getText() == null ? "" : description.getText();
            double room = height - 5; // cards.css 설명 칸 위아래 여백(4 + 1)
            if (!fits(text, 18, inner, room)) {
                description.getStyleClass().add(fits(text, 15, inner, room) ? "art-card-text-long" : "art-card-text-tiny");
            }
        }
        var panel = new VBox(description);
        panel.setAlignment(Pos.CENTER);
        panel.setPadding(new Insets(4, 4, 1, 4));
        panel.setMinHeight(0);
        panel.setPrefWidth(width);
        panel.setMaxWidth(width);
        panel.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(panel, Priority.ALWAYS);
        panel.getStyleClass().add("art-card-text-panel");
        return panel;
    }

    /**
     * 버튼을 카드 틀로 꾸민다. 내용 위에 네 모서리 장식을 얹어 그래픽으로 넣고,
     * 등급 색 클래스를 붙인다. 버튼 크기와 기존 스타일 클래스는 건드리지 않는다.
     */
    static void dress(Button button, Node content, double width, double height, CardRarity rarity) {
        var frame = new StackPane(content);
        double w = width - PAD_X * 2;
        double h = height - PAD_Y * 2;
        frame.setMinSize(w, h);
        frame.setPrefSize(w, h);
        frame.setMaxSize(w, h);
        frame.getStyleClass().add("art-card-frame");
        StackPane.setAlignment(content, Pos.TOP_CENTER);
        // 안쪽 금박 선(버튼 가장자리에서 약 5px) 모서리에 작은 마름모를 둔다. 장식 칸 반지름은 3.
        double dx = PAD_X + 3 - 5;
        double dy = PAD_Y + 3 - 5;
        frame.getChildren().addAll(
                corner(Pos.TOP_LEFT, -dx, -dy), corner(Pos.TOP_RIGHT, dx, -dy),
                corner(Pos.BOTTOM_LEFT, -dx, dy), corner(Pos.BOTTOM_RIGHT, dx, dy));
        button.setGraphic(frame);
        button.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        button.getStyleClass().addAll("art-card", "art-" + styleOf(rarity));
    }

    /** 한글 한 글자를 글씨 크기만큼 넓다고 보고 줄 수를 어림한다(줄 높이는 글씨의 약 1.25배). */
    static boolean fits(String text, double size, double width, double height) {
        int perLine = Math.max(1, (int) Math.floor(width / size));
        int lines = 0;
        for (String line : text.split("\n", -1)) {
            lines += Math.max(1, (line.strip().length() + perLine - 1) / perLine);
        }
        return lines * size * 1.25 <= height;
    }

    static String styleOf(CardRarity rarity) {
        return switch (rarity == null ? CardRarity.BASIC : rarity) {
            case RARE -> "rarity-rare";
            case LEGENDARY -> "rarity-legendary";
            default -> "rarity-basic";
        };
    }

    private static Node corner(Pos pos, double dx, double dy) {
        var gem = new Rectangle(6, 6);
        gem.setRotate(45);
        gem.getStyleClass().add("art-card-corner");
        var dot = new Rectangle(2.4, 2.4);
        dot.setRotate(45);
        dot.getStyleClass().add("art-card-corner-dot");
        var holder = new StackPane(gem, dot);
        holder.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        holder.setMouseTransparent(true);
        holder.setManaged(true);
        holder.setTranslateX(dx);
        holder.setTranslateY(dy);
        StackPane.setAlignment(holder, pos);
        return holder;
    }
}
