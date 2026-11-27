package chiikawa.client.window;

import chiikawa.client.BattleView;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;

/** Celebration stays on the reward/result screen instead of delaying server progress. */
final class VictoryPortraits extends HBox {
    private final ImageCatalog images;
    private BattleView shownBattle;

    VictoryPortraits(ImageCatalog images) {
        super(8);
        this.images = images;
        setAlignment(Pos.CENTER);
        sceneProperty().addListener((observable, oldScene, scene) -> {
            if (scene == null) getChildren().forEach(node -> ((CharacterSprite) node).idle());
        });
    }

    void refresh(GameSession session, boolean victory) {
        setVisible(victory); setManaged(victory);
        if (!victory) {
            getChildren().clear(); shownBattle = null;
            return;
        }
        if (shownBattle == session.battle()) return;
        shownBattle = session.battle();
        getChildren().clear();
        for (var player : shownBattle.players()) {
            if (!"ALIVE".equals(player.state()) || player.hp() <= 0) continue;
            var sprite = images.sprite(player.character(), 52);
            sprite.setAccessibleText(player.nickname() + " · 승리");
            getChildren().add(sprite);
            sprite.play(CharacterMotion.VICTORY);
        }
    }
}
