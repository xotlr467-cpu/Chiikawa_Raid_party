package chiikawa.client.window;

import chiikawa.common.model.ForestOffer;
import chiikawa.common.protocol.RunEntries.MemberState;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** 팀 투표 화면. 고를 수 있는 선택지와 투표 결과는 서버가 정한다. */
final class ForestEventPane extends BorderPane implements GameWindow.Screen {
    private final GameSession session;
    private final RunClock clock;
    private final HBox party = new HBox(12);
    private final Map<ForestOffer, Button> buttons = new EnumMap<>(ForestOffer.class);
    private final Map<ForestOffer, Label> voters = new EnumMap<>(ForestOffer.class);
    private final Label locked = new Label();

    ForestEventPane(GameSession session, Runnable requestLeave) {
        this.session = session;
        clock = new RunClock(session);
        setPadding(new Insets(24));
        var title = new Label("숲속 상인");
        title.getStyleClass().add("screen-title");
        var instruction = new Label("팀에서 하나를 고르세요. 동점은 방장 표를 따르고, 표가 없으면 약초를 받습니다.");
        instruction.getStyleClass().add("subtitle");
        setTop(new VBox(8, title, instruction, clock));

        var offers = new HBox(18);
        offers.setAlignment(Pos.CENTER);
        for (ForestOffer offer : ForestOffer.values()) {
            offers.getChildren().add(makeOffer(offer));
        }
        party.setAlignment(Pos.CENTER);
        locked.getStyleClass().add("status-line");
        var content = new VBox(18, party, offers, locked);
        content.setAlignment(Pos.CENTER);
        setCenter(content);

        var leave = new Button("나가기");
        leave.getStyleClass().add("leave-button");
        leave.setOnAction(event -> requestLeave.run());
        setBottom(leave);
    }

    private Button makeOffer(ForestOffer offer) {
        var title = new Label(offer.title());
        title.getStyleClass().add("section-title");
        var description = new Label(offer.description());
        description.setWrapText(true);
        description.setMaxWidth(340);
        var voteList = new Label();
        voteList.setWrapText(true);
        voteList.setMaxWidth(340);
        var button = new Button();
        button.getStyleClass().add("choice-card");
        button.setGraphic(new VBox(12, title, description, voteList));
        button.setPrefSize(405, 154);
        button.setOnAction(event -> session.vote(offer.name()));
        buttons.put(offer, button);
        voters.put(offer, voteList);
        return button;
    }

    @Override public Node node() { return this; }

    @Override public void refresh() {
        clock.refresh();
        var run = session.run();
        var ownVote = run.voteOf(session.room().nickname()).orElse("");
        party.getChildren().setAll(run.party().orElse(List.of()).stream()
                .filter(member -> member.state() != MemberState.LEFT)
                .map(member -> new Label(member.nickname() + " · HP " + member.hp() + "/" + member.maxHp()))
                .toList());
        for (ForestOffer offer : ForestOffer.values()) {
            Button button = buttons.get(offer);
            button.setDisable(!run.options().contains(offer.name()));
            String names = String.join(", ", run.votes().stream().filter(vote -> vote.node().equals(offer.name()))
                    .map(vote -> vote.nickname()).toList());
            boolean selected = offer.name().equals(ownVote);
            String summary = (selected ? "내 선택 · " : "") + (names.isEmpty() ? "아직 투표 없음" : names);
            voters.get(offer).setText(summary);
            button.getStyleClass().remove("event-picked");
            if (selected) button.getStyleClass().add("event-picked");
            button.setAccessibleText(offer.title() + " · " + offer.description() + " · " + summary);
        }
        locked.setText(buttons.get(ForestOffer.UPGRADE).isDisabled()
                ? "팀원 모두가 HP를 지불하고 강화할 카드가 한 장씩 있어야 합니다."
                : "강화로 결정되면 HP가 먼저 차감되고, 이어서 각자 강화할 카드를 고릅니다.");
    }
}
