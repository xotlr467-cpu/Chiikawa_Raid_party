package chiikawa.client.window;

import chiikawa.common.protocol.Message;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;

/** 설치본 classpath로 실행하는 접속 화면 배치 확인. 인자: 저장할 PNG 경로. */
public final class WindowConnectSmoke {
    public static void main(String[] args) throws Exception {
        var done = new CompletableFuture<Void>();
        Platform.startup(() -> {
            try {
                Outbox outbox = new Outbox() {
                    public void connect(String host, int port, Message first) {}
                    public void send(Message message) {}
                    public void close() {}
                };
                var pane = new ConnectPane(new GameSession(outbox), new ImageCatalog());
                Parent root = (Parent) pane.node();
                Scene scene = new Scene(root, 1280, 720);
                GameWindow.View.addStyles(scene.getStylesheets());
                root.applyCss();
                root.layout();
                if (!root.lookupAll(".scroll-pane").isEmpty()) {
                    throw new AssertionError("접속 화면에 스크롤이 있음");
                }
                var controls = new java.util.HashSet<javafx.scene.Node>();
                for (String selector : new String[]{".label", ".text-field", ".button"}) {
                    controls.addAll(root.lookupAll(selector));
                }
                if (root.lookupAll(".text-field").size() != 3 || root.lookupAll(".button").size() != 1) {
                    throw new AssertionError("접속 입력/버튼 누락");
                }
                boolean foundHelp = false;
                for (var node : controls) {
                    var bounds = node.localToScene(node.getBoundsInLocal());
                    if (bounds.getMinX() < 0 || bounds.getMinY() < 0
                            || bounds.getMaxX() > 1280 || bounds.getMaxY() > 720) {
                        throw new AssertionError("판 밖 요소: " + node + " " + bounds);
                    }
                    if (node instanceof Label label && label.getText().contains("다른 컴퓨터")) {
                        foundHelp = true;
                        System.out.println("안내 영역: " + bounds);
                    }
                }
                if (!foundHelp) { throw new AssertionError("주소 안내 누락"); }
                WritableImage snapshot = root.snapshot(null, null);
                BufferedImage png = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < 720; y++) {
                    for (int x = 0; x < 1280; x++) {
                        png.setRGB(x, y, snapshot.getPixelReader().getArgb(x, y));
                    }
                }
                ImageIO.write(png, "png", new File(args[0]));
                System.out.println("PASS: 1280x720, 안내/입력/버튼 판 안, 스크롤 없음");
                done.complete(null);
            } catch (Throwable failure) {
                done.completeExceptionally(failure);
            }
        });
        try { done.get(); } finally { Platform.exit(); }
    }
}
