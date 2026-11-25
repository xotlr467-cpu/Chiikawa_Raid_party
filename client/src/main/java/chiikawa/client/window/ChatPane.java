package chiikawa.client.window;

import chiikawa.client.window.GameSession.ChatEntry;
import chiikawa.common.protocol.ChatRules;
import chiikawa.common.protocol.Protocol;
import java.util.List;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * 모든 입장 화면에 공통으로 놓는 채팅 (006, 007 contracts/window-layout.md 3번).
 * 판 아래 40px 채팅 줄(기록 열기·최근 글·입력·보내기·빠른 신호)과, 열었을 때만 판 위에 겹치는 글 목록으로 나뉜다.
 * 접힌 동안 새 글은 판 위에 띄우지 않고 채팅 줄의 최근 글 칸에서 잠깐 강조한다.
 * 접힘·안 읽은 수는 ChatFold가 정한다. 화면 스레드에서만 갱신한다.
 */
final class ChatPane {
    static final double BAR_HEIGHT = 40;
    static final double PANEL_WIDTH = 480;
    static final double PANEL_HEIGHT = 260;
    /** 펼친 목록의 아래 끝과 판 아래 끝 사이. 로비·보상·결과 화면 아래 버튼 줄(나가기·건너뛰기)을 덮지 않는다. */
    static final double PANEL_BOTTOM = BAR_HEIGHT + 76;
    static final double PREVIEW_WIDTH = 210;
    static final Duration FRESH_TIME = Duration.seconds(4);

    private final GameSession session;
    private final ChatFold fold = new ChatFold();
    private final HBox bar;
    private final VBox panel;
    private final Label preview = new Label();
    private final Label latency = new Label("응답 측정 중");
    private final ListView<ChatEntry> entries = new ListView<>();
    private final TextField input = new TextField();
    private final ToggleButton history = new ToggleButton();
    private final PauseTransition freshTimer = new PauseTransition(FRESH_TIME);
    private List<ChatEntry> shown = List.of();

    ChatPane(GameSession session) {
        this.session = session;

        history.setAccessibleText("채팅 기록 열기");
        history.setOnAction(event -> {
            if (history.isSelected()) expand();
            else collapse();
        });
        input.setPromptText("채팅 · 200자까지 · Enter로 보내기");
        input.setAccessibleText("채팅 입력");
        input.setOnAction(event -> send());
        input.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE && fold.expanded()) {
                collapse();
                event.consume();
            }
        });
        var send = new Button("보내기");
        send.setOnAction(event -> send());
        // 최근 글 칸: 접힌 채로도 가장 최근 글을 보고, 누르면 목록을 펼친다 (007 FR-014).
        preview.getStyleClass().add("chat-preview");
        preview.setPrefWidth(PREVIEW_WIDTH);
        preview.setMinWidth(PREVIEW_WIDTH);
        preview.setMaxWidth(PREVIEW_WIDTH);
        preview.setOnMouseClicked(event -> expand());
        bar = new HBox(6, history, preview, input, send);
        for (String text : ChatRules.QUICK_SIGNALS) {
            var button = new Button(text);
            button.getStyleClass().add("quick-signal");
            button.setOnAction(event -> session.sendChat(text));
            bar.getChildren().add(button);
        }
        latency.setMinWidth(110);
        latency.setPrefWidth(110);
        latency.setMaxWidth(110);
        latency.setAccessibleText("내 응답 속도");
        bar.getChildren().add(latency);
        HBox.setHgrow(input, Priority.ALWAYS);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(4, 12, 4, 12));
        bar.setMinHeight(BAR_HEIGHT);
        bar.setPrefHeight(BAR_HEIGHT);
        bar.setMaxHeight(BAR_HEIGHT);
        bar.getStyleClass().add("chat-bar");

        var title = new Label("채팅 기록 · 최근 " + Protocol.CHAT_HISTORY_LIMIT + "개");
        title.getStyleClass().add("chat-panel-title");
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var close = new Button("접기");
        close.setOnAction(event -> collapse());
        var header = new HBox(8, title, spacer, close);
        header.setAlignment(Pos.CENTER_LEFT);
        entries.setPlaceholder(new Label("방의 모두와 대화하세요"));
        entries.setCellFactory(view -> new ListCell<>() {
            private final Label line = new Label();
            {
                line.setWrapText(true);
                line.prefWidthProperty().bind(view.widthProperty().subtract(30));
            }
            @Override protected void updateItem(ChatEntry entry, boolean empty) {
                super.updateItem(entry, empty);
                line.setText(empty || entry == null ? "" : entry.toString());
                setText(null);
                setGraphic(empty || entry == null ? null : line);
            }
        });
        VBox.setVgrow(entries, Priority.ALWAYS);
        panel = new VBox(6, header, entries);
        panel.setPrefSize(PANEL_WIDTH, PANEL_HEIGHT);
        panel.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        panel.getStyleClass().add("chat-panel");
        panel.setVisible(false);

        freshTimer.setOnFinished(event -> {
            fold.clearFresh();
            render();
        });
    }

    /** 판 아래 채팅 줄. */
    Node bar() { return bar; }

    /** 열었을 때 판 위에 겹치는 글 목록. */
    Node panel() { return panel; }

    private void send() {
        if (session.sendChat(input.getText())) input.clear();
    }

    private void expand() {
        fold.expand();
        freshTimer.stop();
        render();
        if (!shown.isEmpty()) entries.scrollTo(shown.size() - 1);
        input.requestFocus();
    }

    private void collapse() {
        fold.collapse();
        render();
    }

    void refresh() {
        var rtt = session.lastRttMs();
        latency.setText(rtt.isPresent() ? "응답 " + rtt.getAsLong() + "ms" : "응답 측정 중");
        latency.setStyle("-fx-font-size: 12px; -fx-text-fill: "
                + (rtt.orElse(0) >= 500 ? "#ed9b40" : "#9ba6b4") + ";");
        boolean joined = session.canChat();
        boolean arrived = fold.sync(joined, session.chatReceived(), session.chatEntries(), session.room().nickname());
        if (!joined) {
            input.clear();
            freshTimer.stop();
        }
        bar.setVisible(joined);
        bar.setManaged(joined);
        var current = session.chatEntries();
        if (!shown.equals(current)) {
            shown = current;
            entries.getItems().setAll(current);
            if (!current.isEmpty()) entries.scrollTo(current.size() - 1);
        }
        if (arrived) freshTimer.playFromStart();
        render();
    }

    private void render() {
        boolean joined = session.canChat();
        boolean open = joined && fold.expanded();
        panel.setVisible(open);
        history.setSelected(open);
        int unread = fold.unread();
        history.setText((open ? "기록 ▼" : "기록 ▲") + (unread > 0 ? " " + unread : ""));
        history.getStyleClass().remove("chat-unread");
        if (unread > 0) history.getStyleClass().add("chat-unread");
        preview.setText(shown.isEmpty() ? "아직 채팅이 없습니다" : shown.getLast().toString());
        preview.getStyleClass().removeAll("chat-preview-new", "chat-preview-empty");
        if (shown.isEmpty()) preview.getStyleClass().add("chat-preview-empty");
        else if (!open && !fold.fresh().isEmpty()) preview.getStyleClass().add("chat-preview-new");
    }
}
