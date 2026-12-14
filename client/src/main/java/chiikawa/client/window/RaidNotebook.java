package chiikawa.client.window;

import javafx.scene.Group;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;
import javafx.geometry.Rectangle2D;

/** Artwork and live sections share one transform. Printed headings stay part of the image. */
final class RaidNotebook extends StackPane {
    RaidNotebook(ImageCatalog images, VBox party, Label relic, VBox votes, ListView<String> logs) {
        getStyleClass().add("raid-notebook");
        setMinWidth(420); setPrefWidth(480); setMaxWidth(480);
        setMinHeight(0);
        var image = images.image("backgrounds/raid_notebook.png").orElseThrow();
        double width = image.getWidth() * 0.55, height = image.getHeight();
        var page = new Pane();
        page.setMinSize(width, height); page.setPrefSize(width, height); page.setMaxSize(width, height);
        var picture = new ImageView(image);
        picture.setViewport(new Rectangle2D(image.getWidth() * 0.23, 0, width, height));
        picture.setMouseTransparent(true);
        page.getChildren().add(picture);
        party.setSpacing(0);
        votes.setSpacing(0);
        var status = new VBox(8, party, relic);
        section(page, status, width, height, 0.10, 0.255, 0.79, 0.14);
        section(page, votes, width, height, 0.10, 0.47, 0.79, 0.13);
        logs.setMinWidth(0);
        logs.setFixedCellSize(46);
        place(page, logs, width, height, 0.10, 0.70, 0.77, 0.115);
        var scale = new Scale(1, 1, 0, 0);
        page.getTransforms().add(scale);
        getChildren().add(new Group(page));
        Runnable fit = () -> {
            double factor = Math.min(getWidth() / width, getHeight() / height);
            scale.setX(factor); scale.setY(factor);
        };
        widthProperty().addListener(observable -> fit.run());
        heightProperty().addListener(observable -> fit.run());
    }

    private static void section(Pane page, Region contents, double width, double height,
                                double x, double y, double w, double h) {
        var scroll = new ScrollPane(contents);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        place(page, scroll, width, height, x, y, w, h);
    }

    private static void place(Pane page, Region node, double width, double height,
                              double x, double y, double w, double h) {
        node.setManaged(false);
        node.setMinSize(width * w, height * h); node.setMaxSize(width * w, height * h);
        node.resizeRelocate(width * x, height * y, width * w, height * h);
        page.getChildren().add(node);
    }
}
