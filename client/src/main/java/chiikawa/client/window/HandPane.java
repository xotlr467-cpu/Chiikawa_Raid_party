package chiikawa.client.window;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Hand and ally selection. Only GameSession decides what requests to send. */
public final class HandPane extends VBox {
    private final GameSession session;
    private final ImageCatalog images;
    private final HBox cards = new HBox(8);
    private final HBox targets = new HBox(8);

    public HandPane(GameSession session, ImageCatalog images) {
        super(6);
        this.session = session;
        this.images = images;
        setPadding(new Insets(8));
        var scroll = new ScrollPane(cards);
        scroll.setFitToHeight(true);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportHeight(170);
        scroll.setMinHeight(190);
        getChildren().addAll(targets, scroll);
    }

    public void refresh() {
        cards.getChildren().clear();
        for (var card : session.battle().hand()) {
            var choice = CardChoice.from(card, session.battle());
            var description = new Label(choice.description());
            description.setWrapText(true);
            description.setMaxWidth(160);
            var title = new Label(choice.name() + " · 기력 " + choice.cost());
            title.setWrapText(true);
            title.setMaxWidth(160);
            var content = new VBox(3, images.card(choice.kind(), 140, 38),
                    title, description);
            var button = new Button();
            button.setGraphic(content);
            button.setAccessibleText(choice.id() + " " + choice.name() + " 기력 " + choice.cost() + " " + choice.description());
            button.setMinSize(180, 160);
            button.setPrefSize(180, 160);
            button.setMaxSize(180, 160);
            button.setDisable(!choice.usable());
            button.setOpacity(choice.dimmed() ? 0.5 : 1);
            button.setOnAction(event -> session.playCard(choice.id()));
            cards.getChildren().add(button);
        }
        if (cards.getChildren().isEmpty()) cards.getChildren().add(new Label("손패가 없습니다"));
        targets.getChildren().clear();
        session.targetSelection().ifPresent(selection -> {
            targets.getChildren().add(new Label("대상 선택:"));
            for (String nickname : selection.candidates()) {
                var button = new Button(nickname);
                button.setOnAction(event -> session.chooseTarget(nickname));
                targets.getChildren().add(button);
            }
            var cancel = new Button("취소");
            cancel.setOnAction(event -> session.cancelTarget());
            targets.getChildren().add(cancel);
        });
        targets.setVisible(!targets.getChildren().isEmpty());
        targets.setManaged(targets.isVisible());
    }
}
