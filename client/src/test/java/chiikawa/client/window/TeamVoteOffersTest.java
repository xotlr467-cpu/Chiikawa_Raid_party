package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.TeamVoteKind;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** 팀 투표 화면의 선택지 구성과 잠금 안내. 판단은 서버가 보낸 OPTIONS만 따른다. */
class TeamVoteOffersTest {
    private static final String FOCUS = TeamOffer.TRAINING_FOCUS.name();
    private static final String SPAR = TeamOffer.TRAINING_SPAR.name();
    private static final String PASS = TeamOffer.EVENT_PASS.name();

    @Test
    void fixedEventsShowBothOffersOrOnlyPassWhenServerSendsIt() {
        assertEquals(List.of(TeamOffer.TRAINING_FOCUS, TeamOffer.TRAINING_SPAR),
                TeamVotePane.offersOf(TeamVoteKind.TRAINING, List.of(FOCUS, SPAR)));
        assertEquals(List.of(TeamOffer.TRAINING_FOCUS, TeamOffer.TRAINING_SPAR),
                TeamVotePane.offersOf(TeamVoteKind.TRAINING, List.of(FOCUS)));
        assertEquals(List.of(TeamOffer.EVENT_PASS),
                TeamVotePane.offersOf(TeamVoteKind.TRAINING, List.of(PASS)));
        assertEquals(List.of(TeamOffer.SPRING_DRINK, TeamOffer.SPRING_BATHE),
                TeamVotePane.offersOf(TeamVoteKind.SPRING, List.of(TeamOffer.SPRING_DRINK.name())));
    }

    @Test
    void relicOffersStillFollowServerOptions() {
        var options = List.of(TeamOffer.RELIC_BELL.name(), TeamOffer.RELIC_ACORN.name(), PASS);
        assertEquals(List.of(TeamOffer.RELIC_BELL, TeamOffer.RELIC_ACORN),
                TeamVotePane.offersOf(TeamVoteKind.RELIC, options));
    }

    @Test
    void defaultIsTheFirstOfferTheServerAllows() {
        var passOnly = TeamVotePane.offersOf(TeamVoteKind.TRAINING, List.of(PASS));
        assertEquals(Optional.of(TeamOffer.EVENT_PASS), TeamVotePane.defaultOf(passOnly, List.of(PASS)));
        var normal = TeamVotePane.offersOf(TeamVoteKind.TRAINING, List.of(FOCUS, SPAR));
        assertEquals(Optional.of(TeamOffer.TRAINING_FOCUS), TeamVotePane.defaultOf(normal, List.of(FOCUS, SPAR)));
    }

    @Test
    void lockedTextExplainsEachTrainingAndSpringState() {
        assertTrue(TeamVotePane.lockedText(TeamVoteKind.TRAINING, List.of(FOCUS, SPAR)).contains("각자 강화할 카드를 고릅니다"));
        assertTrue(TeamVotePane.lockedText(TeamVoteKind.TRAINING, List.of(FOCUS)).contains("두 장 이상"));
        String pass = TeamVotePane.lockedText(TeamVoteKind.TRAINING, List.of(PASS));
        assertTrue(pass.contains("한 장 이상") && pass.contains("그냥 지나갑니다"), pass);
        assertTrue(TeamVotePane.lockedText(TeamVoteKind.SPRING, List.of(TeamOffer.SPRING_DRINK.name()))
                .contains("한 장 이상"));
        assertEquals("결과는 서버가 정해 모두에게 알립니다.", TeamVotePane.lockedText(TeamVoteKind.SPRING,
                List.of(TeamOffer.SPRING_DRINK.name(), TeamOffer.SPRING_BATHE.name())));
    }
}
