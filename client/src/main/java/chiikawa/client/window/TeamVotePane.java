package chiikawa.client.window;

import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.TeamVoteKind;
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
final class TeamVotePane extends BorderPane implements GameWindow.Screen {
    private final GameSession session;
    private final RunClock clock;
    private final HBox party = new HBox(12);
    private final Map<TeamOffer, Button> buttons = new EnumMap<>(TeamOffer.class);
    private final Map<TeamOffer, Label> voters = new EnumMap<>(TeamOffer.class);
    private final Label title = new Label();
    private final Label instruction = new Label();
    private final HBox offers = new HBox(18);
    private TeamVoteKind shown;
    private final Label locked = new Label();

    TeamVotePane(GameSession session, Runnable requestLeave) {
        this.session = session;
        clock = new RunClock(session);
        setPadding(new Insets(24));
        title.getStyleClass().add("screen-title");
        instruction.getStyleClass().add("subtitle");
        setTop(new VBox(8, title, instruction, clock));

        offers.setAlignment(Pos.CENTER);
        for (TeamOffer offer : TeamOffer.values()) makeOffer(offer);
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

    private void makeOffer(TeamOffer offer) {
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
    }

    @Override public Node node() { return this; }

    @Override public void refresh() {
        clock.refresh();
        var run = session.run();
        TeamVoteKind kind = run.teamVoteKind();
        if (shown != kind) {
            shown = kind;
            title.setText(kind.title());
            instruction.setText("동점은 방장 표를 따릅니다. 표가 없으면 ‘" + kind.offers().getFirst().title() + "’가 선택됩니다.");
            offers.getChildren().setAll(kind.offers().stream().map(buttons::get).toList());
        }
        var ownVote = run.voteOf(session.room().nickname()).orElse("");
        party.getChildren().setAll(run.party().orElse(List.of()).stream()
                .filter(member -> member.state() != MemberState.LEFT)
                .map(member -> new Label(member.nickname() + " · HP " + member.hp() + "/" + member.maxHp()))
                .toList());
        for (TeamOffer offer : kind.offers()) {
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
        locked.setText(switch (kind) {
            case MERCHANT -> buttons.get(TeamOffer.UPGRADE).isDisabled()
                    ? "팀원 모두가 HP를 지불하고 강화할 카드가 한 장씩 있어야 합니다."
                    : "강화가 정해지면 HP를 먼저 지불한 뒤 각자 카드를 고릅니다.";
            case CAMP -> buttons.get(TeamOffer.REMOVE).isDisabled()
                    ? "팀원 모두가 HP를 지불하고, 카드 제거 후에도 덱에 카드 5장 이상이 있어야 합니다."
                    : "덱 정리가 정해지면 HP를 먼저 지불한 뒤 각자 카드를 고릅니다.";
            case AMBUSH, RELIC -> "";
        });
    }
}
