package chiikawa.client.window;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;

/**
 * 그림 읽기 (data-model 6번). 한 번 읽은 결과는 실패도 기억해 다시 읽지 않는다.
 * 그림이 없거나 읽지 못하면 이름 글자와 색 칸으로 대신 보여 준다(FR-025). 화면 스레드에서만 쓴다.
 */
public final class ImageCatalog {
    private final Map<String, Optional<Image>> loaded = new HashMap<>();

    public Optional<Image> image(String path) {
        return loaded.computeIfAbsent(path, ImageCatalog::load);
    }

    public Node character(Character character, double size) {
        return view(ImagePaths.character(character), character.displayName(),
                "image-fallback-" + character.name().toLowerCase(), size, size);
    }

    public Node monster(String name, double size) {
        return view(ImagePaths.monster(), name, "image-fallback-monster", size, size);
    }

    public Node monster(chiikawa.common.model.MonsterKind kind, String name, double size) {
        return view(ImagePaths.monster(kind), name, "image-fallback-monster", size, size);
    }

    public Node card(CardKind kind, double width, double height) {
        return view(ImagePaths.card(kind), kind.displayName(), "image-fallback-card", width, height);
    }

    private Node view(String path, String name, String fallbackStyle, double width, double height) {
        Optional<Image> image = image(path);
        if (image.isPresent()) {
            ImageView view = new ImageView(image.get());
            view.setFitWidth(width);
            view.setFitHeight(height);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            return view;
        }
        Label label = new Label(name);
        label.setWrapText(true);
        StackPane box = new StackPane(label);
        box.setAlignment(Pos.CENTER);
        box.setMinSize(width, height);
        box.setPrefSize(width, height);
        box.setMaxSize(width, height);
        box.getStyleClass().addAll("image-fallback", fallbackStyle);
        return box;
    }

    private static Optional<Image> load(String path) {
        URL url = ImageCatalog.class.getClassLoader().getResource(path);
        if (url == null) {
            return Optional.empty();
        }
        Image image = new Image(url.toExternalForm());
        return image.isError() ? Optional.empty() : Optional.of(image);
    }
}
