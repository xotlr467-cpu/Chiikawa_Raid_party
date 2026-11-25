package chiikawa.client.window;

import chiikawa.common.protocol.ChatRules;
import java.util.List;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** 모든 입장 화면에 공통으로 놓는 채팅. 창의 FX 스레드에서만 갱신한다. */
final class ChatPane extends VBox {
    static final double HEIGHT = 160;
    private final GameSession session;
    private final ListView<GameSession.ChatEntry> entries = new ListView<>();
    private final TextField input = new TextField();
    private List<GameSession.ChatEntry> shown = List.of();

    ChatPane(GameSession session) {
        super(4);
        this.session = session;
        setPadding(new Insets(5, 12, 5, 12));
        setMinHeight(HEIGHT); setPrefHeight(HEIGHT); setMaxHeight(HEIGHT);
        setStyle("-fx-border-color: #bdcbd3; -fx-border-width: 1 0 0 0;");
        input.setPromptText("채팅 · 200자까지 · Enter로 보내기");
        input.setAccessibleText("채팅 입력");
        input.setOnAction(event -> send());
        var send = new Button("보내기");
        send.setOnAction(event -> send());
        var signals = new HBox(6, new Label("빠른 신호"));
        for (String text : ChatRules.QUICK_SIGNALS) {
            var button = new Button(text);
            button.setOnAction(event -> session.sendChat(text));
            signals.getChildren().add(button);
        }
        var compose = new HBox(6, input, send);
        HBox.setHgrow(input, Priority.ALWAYS);
        VBox.setVgrow(entries, Priority.ALWAYS);
        entries.setMinHeight(40);
        entries.setPlaceholder(new Label("방의 모두와 대화하세요"));
        entries.setCellFactory(view -> new ListCell<>() {
            private final Label line = new Label();
            {
                line.setWrapText(true);
                line.prefWidthProperty().bind(view.widthProperty().subtract(42));
            }
            @Override protected void updateItem(GameSession.ChatEntry entry, boolean empty) {
                super.updateItem(entry, empty);
                line.setText(empty || entry == null ? "" : entry.toString());
                setText(null); setGraphic(empty || entry == null ? null : line);
            }
        });
        getChildren().addAll(entries, signals, compose);
    }

    private void send() {
        if (session.sendChat(input.getText())) input.clear();
    }

    void refresh() {
        boolean joined = session.canChat();
        setVisible(joined); setManaged(joined);
        if (!joined) input.clear();
        var current = session.chatEntries();
        if (!shown.equals(current)) {
            shown = current;
            entries.getItems().setAll(current);
            if (!current.isEmpty()) entries.scrollTo(current.size() - 1);
        }
    }
}
