package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.model.TeamOffer;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.server.battle.Card;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** 맑은 샘·숲속 수련장의 강화 가능 카드 조건과, 모두 막혔을 때의 무료 통과. */
class RunUpgradeGuardTest {

    /**
     * 2-1을 이벤트로 바꾸고, 1-1 전투 중에 사람마다 강화 가능 카드를 {@code upgradable[i]}장만 남긴 뒤 도착한다.
     */
    private static Run arriving(NodeKind kind, List<String> names, int... upgradable) {
        var players = names.stream().map(name -> new PlayerEntry(name, Character.USAGI, true)).toList();
        var nodes = MAP.nodes().stream().map(node -> node.id().equals("2-1") ? new MapNode("2-1", kind, null) : node)
                .toList();
        var run = new Run(players, new RunMap(nodes, MAP.edges()), new Random(1));
        accepted(run.start());
        for (String name : names) accepted(run.vote(name, "1-1"));
        for (int i = 0; i < names.size(); i++) keepUpgradable(run, names.get(i), upgradable[i]);
        win(run);
        assertEquals(RunPhase.EVENT, run.phase());
        return run;
    }

    /**
     * 강화 가능한 카드를 {@code keep}장만 최대 직전 단계로 남기고 나머지는 최대 단계로 올린다.
     * 남긴 카드는 한 번 강화하면 최대 단계가 되어 더 강화할 수 없다.
     */
    private static void keepUpgradable(Run run, String name, int keep) {
        var player = run.player(name);
        int kept = 0;
        for (Card card : new ArrayList<>(player.deck())) {
            if (!card.card().canUpgrade()) continue;
            if (kept < keep) {
                kept++;
                player.replaceCard(new Card(card.id(), new CardRef(card.card().kind(), CardRef.MAX_LEVEL - 1)));
                continue;
            }
            var maxed = card.card();
            while (maxed.canUpgrade()) maxed = maxed.upgrade();
            player.replaceCard(new Card(card.id(), maxed));
        }
        assertEquals(keep, upgradable(run, name));
    }

    private static long upgradable(Run run, String name) {
        return run.player(name).deck().stream().filter(card -> card.card().canUpgrade()).count();
    }

    private static List<String> options(Run run) {
        String raw = field(run.snapshot(0), Message.OPTIONS);
        return raw.isEmpty() ? List.of() : List.of(raw.split(","));
    }

    private static List<Card> deckCopy(Run run, String name) {
        return List.copyOf(run.player(name).deck());
    }

    // ---- 맑은 샘 ----

    @Test
    void springBatheNeedsOneUpgradableCardForEveryone() {
        var ok = arriving(NodeKind.SPRING, List.of("가", "나"), 1, 2);
        assertEquals(List.of(TeamOffer.SPRING_DRINK.name(), TeamOffer.SPRING_BATHE.name()), options(ok));

        var blocked = arriving(NodeKind.SPRING, List.of("가", "나", "다"), 2, 1, 0);
        assertEquals(List.of(TeamOffer.SPRING_DRINK.name()), options(blocked));
        assertEquals(RejectCode.OPTION_INVALID, rejected(blocked.vote("가", TeamOffer.SPRING_BATHE.name())));
        assertEquals(RejectCode.OPTION_INVALID, rejected(blocked.vote("가", TeamOffer.EVENT_PASS.name())));
    }

    @Test
    void springBatheStillUpgradesWhenAllowed() {
        var run = arriving(NodeKind.SPRING, List.of("가"), 1);
        accepted(run.vote("가", TeamOffer.SPRING_BATHE.name()));
        assertEquals(0, upgradable(run, "가"));
        assertEquals(RunPhase.BATTLE, run.phase());
    }

    // ---- 숲속 수련장 ----

    @Test
    void trainingSparNeedsTwoDistinctUpgradableCardsForEveryone() {
        var both = arriving(NodeKind.TRAINING, List.of("가", "나"), 2, 5);
        assertEquals(List.of(TeamOffer.TRAINING_FOCUS.name(), TeamOffer.TRAINING_SPAR.name()), options(both));

        var focusOnly = arriving(NodeKind.TRAINING, List.of("가", "나"), 2, 1);
        assertEquals(List.of(TeamOffer.TRAINING_FOCUS.name()), options(focusOnly));
        int hp = focusOnly.player("가").hp();
        assertEquals(RejectCode.OPTION_INVALID, rejected(focusOnly.vote("가", TeamOffer.TRAINING_SPAR.name())));
        assertEquals(hp, focusOnly.player("가").hp());
        assertEquals(RunPhase.EVENT, focusOnly.phase());
    }

    @Test
    void trainingSparUpgradesExactlyTwoWhenEveryoneHasTwo() {
        var run = arriving(NodeKind.TRAINING, List.of("가"), 2);
        accepted(run.vote("가", TeamOffer.TRAINING_SPAR.name()));
        assertEquals(0, upgradable(run, "가"));
        assertEquals(26, run.player("가").hp());
        assertEquals(RunPhase.BATTLE, run.phase());
    }

    @Test
    void mixedZeroOneTwoLocksTrainingAndOffersOnlyAFreePass() {
        var run = arriving(NodeKind.TRAINING, List.of("가", "나", "다"), 0, 1, 2);
        assertEquals(List.of(TeamOffer.EVENT_PASS.name()), options(run));
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.vote("가", TeamOffer.TRAINING_FOCUS.name())));
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.vote("나", TeamOffer.TRAINING_SPAR.name())));

        var hp = List.of(run.player("가").hp(), run.player("나").hp(), run.player("다").hp());
        var decks = List.of(deckCopy(run, "가"), deckCopy(run, "나"), deckCopy(run, "다"));
        for (String name : List.of("가", "나", "다")) accepted(run.vote(name, TeamOffer.EVENT_PASS.name()));
        assertEquals(RunPhase.BATTLE, run.phase());
        assertEquals(hp, List.of(run.player("가").hp(), run.player("나").hp(), run.player("다").hp()));
        assertEquals(decks, List.of(deckCopy(run, "가"), deckCopy(run, "나"), deckCopy(run, "다")));
    }

    @Test
    void timeoutWithEverythingLockedPassesWithoutHpLossOrStall() {
        var run = arriving(NodeKind.TRAINING, List.of("가", "나"), 0, 0);
        assertEquals(List.of(TeamOffer.EVENT_PASS.name()), options(run));
        run.player("가").setHp(1);
        int hp = run.player("나").hp();
        var deck = deckCopy(run, "가");
        accepted(run.timeout(run.timerSeq()));
        assertEquals(RunPhase.BATTLE, run.phase());
        assertEquals(1, run.player("가").hp());
        assertEquals(hp, run.player("나").hp());
        assertEquals(deck, deckCopy(run, "가"));
    }

    @Test
    void timeoutWithFocusOnlyStillOpensTheUpgradeChoice() {
        var run = arriving(NodeKind.TRAINING, List.of("가", "나"), 1, 1);
        accepted(run.timeout(run.timerSeq()));
        assertEquals(RunPhase.UPGRADE, run.phase());
        assertEquals(30, run.player("가").hp());
    }

    @Test
    void leavingTheBlockingMemberReopensOffersAndDropsStalePassVotes() {
        var run = arriving(NodeKind.TRAINING, List.of("가", "나"), 2, 0);
        assertEquals(List.of(TeamOffer.EVENT_PASS.name()), options(run));
        accepted(run.vote("가", TeamOffer.EVENT_PASS.name()));
        accepted(run.leave("나"));
        assertEquals(RunPhase.EVENT, run.phase());
        assertEquals(List.of(TeamOffer.TRAINING_FOCUS.name(), TeamOffer.TRAINING_SPAR.name()), options(run));
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.vote("가", TeamOffer.EVENT_PASS.name())));
        accepted(run.vote("가", TeamOffer.TRAINING_SPAR.name()));
        assertEquals(0, upgradable(run, "가"));
    }
}
