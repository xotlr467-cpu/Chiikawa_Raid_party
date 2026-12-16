package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.TeamVoteKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.server.battle.Card;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 016: 팀 이벤트 12종(기존 3종 + 새 9종)의 선택지와 실제 효과. */
class RunNewEventsTest {
    private static final List<NodeKind> NEW_EVENTS = List.of(NodeKind.SPRING, NodeKind.SHRINE, NodeKind.ACORN_NEST,
            NodeKind.SPORE_CAVE, NodeKind.CHIMERA_LAIR, NodeKind.TRAINING, NodeKind.LIBRARY, NodeKind.MYSTERY_BOX,
            NodeKind.ELDER);

    /** 2-1 칸을 이벤트로 바꾸고 1-1 전투를 이겨 이벤트 투표 앞까지 온다. */
    private static Run arriving(NodeKind kind, long seed, String... names) {
        var players = Arrays.stream(names).map(name -> new PlayerEntry(name, Character.USAGI, true)).toList();
        var nodes = MAP.nodes().stream().map(node -> node.id().equals("2-1") ? new MapNode("2-1", kind, null) : node)
                .toList();
        var run = new Run(players, new RunMap(nodes, MAP.edges()), new Random(seed));
        accepted(run.start());
        for (String name : names) accepted(run.vote(name, "1-1"));
        win(run);
        assertEquals(RunPhase.EVENT, run.phase());
        return run;
    }

    private static Run arriving(NodeKind kind, String... names) {
        return arriving(kind, 1, names);
    }

    private static List<Message> logs(List<RunResult.Outgoing> out, String event) {
        return out.stream().map(RunResult.Outgoing::message)
                .filter(message -> message.type() == MessageType.RUN_LOG && event.equals(field(message, Message.EVENT)))
                .toList();
    }

    private static long upgraded(Run run, String name) {
        return run.player(name).deck().stream().filter(card -> card.card().upgraded()).count();
    }

    @Test
    void twelveTeamEventsWithDistinctOffers() {
        long events = Arrays.stream(NodeKind.values()).filter(NodeKind::isTeamEvent).count();
        assertEquals(12, events);
        Set<TeamOffer> seen = new HashSet<>();
        for (NodeKind kind : NodeKind.values()) {
            if (!kind.isTeamEvent()) continue;
            TeamVoteKind vote = TeamVoteKind.at(kind);
            assertEquals(2, vote.offers().size());
            for (TeamOffer offer : vote.offers()) assertTrue(seen.add(offer), "중복 선택지: " + offer);
        }
        assertEquals(TeamVoteKind.MERCHANT, TeamVoteKind.at(NodeKind.EVENT));
        assertEquals(TeamVoteKind.CAMP, TeamVoteKind.at(NodeKind.DECK_CAMP));
        assertEquals(TeamVoteKind.AMBUSH, TeamVoteKind.at(NodeKind.AMBUSH));
        for (NodeKind kind : NEW_EVENTS) {
            assertFalse(kind.isBattle());
            assertEquals(kind.name(), TeamVoteKind.at(kind).name());
        }
    }

    @Test
    void everyNewEventOpensATeamVoteWithItsOffers() {
        for (NodeKind kind : NEW_EVENTS) {
            var run = arriving(kind, "가");
            String expected = String.join(",", TeamVoteKind.at(kind).offers().stream().map(TeamOffer::name).toList());
            assertEquals(expected, field(run.snapshot(0), Message.OPTIONS), kind.name());
        }
    }

    @Test
    void springHealsOrUpgradesARandomCard() {
        var drink = arriving(NodeKind.SPRING, "가");
        drink.player("가").setHp(10);
        accepted(drink.vote("가", TeamOffer.SPRING_DRINK.name()));
        assertEquals(17, drink.player("가").hp());
        assertEquals(RunPhase.BATTLE, drink.phase());

        var bathe = arriving(NodeKind.SPRING, "가");
        long before = upgraded(bathe, "가");
        var out = accepted(bathe.vote("가", TeamOffer.SPRING_BATHE.name()));
        assertEquals(before + 1, upgraded(bathe, "가"));
        assertEquals(1, logs(out, "UPGRADE").size());
        assertEquals(30, bathe.player("가").hp());
    }

    @Test
    void shrinePrayHealsOnlyTheLowestAndOfferPaysForAMidBossReward() {
        var pray = arriving(NodeKind.SHRINE, "가", "나");
        pray.player("가").setHp(20);
        pray.player("나").setHp(5);
        accepted(pray.vote("가", TeamOffer.SHRINE_PRAY.name()));
        accepted(pray.vote("나", TeamOffer.SHRINE_PRAY.name()));
        assertEquals(20, pray.player("가").hp());
        assertEquals(17, pray.player("나").hp());

        var offer = arriving(NodeKind.SHRINE, "가");
        var out = accepted(offer.vote("가", TeamOffer.SHRINE_OFFER.name()));
        assertEquals(24, offer.player("가").hp());
        assertEquals(RunPhase.REWARD, offer.phase());
        var choices = ChoiceOption.decodeList(field(last(out, MessageType.CHOICES), Message.OPTIONS));
        assertEquals(1, choices.stream().filter(option -> option.card().upgraded()).count());
        int size = offer.player("가").deck().size();
        accepted(offer.choose("가", choices.getFirst().id()));
        assertEquals(size + 1, offer.player("가").deck().size());
        assertEquals(RunPhase.BATTLE, offer.phase());
    }

    @Test
    void creatureEventsCanHealSneakOrFightTheirMonster() {
        var gather = arriving(NodeKind.ACORN_NEST, "가");
        gather.player("가").setHp(10);
        accepted(gather.vote("가", TeamOffer.NEST_GATHER.name()));
        assertEquals(13, gather.player("가").hp());

        var sneak = arriving(NodeKind.SPORE_CAVE, "가");
        accepted(sneak.vote("가", TeamOffer.CAVE_SNEAK.name()));
        assertEquals(28, sneak.player("가").hp());
        assertEquals(MonsterKind.DEKATSUYO, sneak.battle().monsterKind());

        var lowSneak = arriving(NodeKind.SPORE_CAVE, "가");
        lowSneak.player("가").setHp(1);
        accepted(lowSneak.vote("가", TeamOffer.CAVE_SNEAK.name()));
        assertEquals(1, lowSneak.player("가").hp());

        record Fight(NodeKind kind, TeamOffer offer, MonsterKind monster) {}
        var fights = List.of(
                new Fight(NodeKind.ACORN_NEST, TeamOffer.NEST_RAID, MonsterKind.ACORN),
                new Fight(NodeKind.SPORE_CAVE, TeamOffer.CAVE_EXPLORE, MonsterKind.SPORE),
                new Fight(NodeKind.CHIMERA_LAIR, TeamOffer.LAIR_FIGHT, MonsterKind.CHIMERA));
        for (var row : fights) {
            var run = arriving(row.kind(), "가");
            accepted(run.vote("가", row.offer().name()));
            assertEquals(row.monster(), run.battle().monsterKind());
            assertEquals("1-1,2-1", field(run.snapshot(0), Message.PATH));
            winBattle(run);
            assertEquals(RunPhase.REWARD, run.phase());
            accepted(run.choose("가", Message.SKIP));
            assertEquals(MonsterKind.DEKATSUYO, run.battle().monsterKind());
        }
    }

    @Test
    void lairBaitLosesARandomCardAndLocksOnSmallDecks() {
        var bait = arriving(NodeKind.CHIMERA_LAIR, "가");
        var out = accepted(bait.vote("가", TeamOffer.LAIR_BAIT.name()));
        assertEquals(9, bait.player("가").deck().size());
        assertEquals(1, logs(out, "REMOVE").size());
        assertEquals(MonsterKind.DEKATSUYO, bait.battle().monsterKind());

        var small = smallDeckBefore(NodeKind.CHIMERA_LAIR);
        assertEquals(TeamOffer.LAIR_FIGHT.name(), field(small.snapshot(0), Message.OPTIONS));
        assertEquals(RejectCode.OPTION_INVALID, rejected(small.vote("가", TeamOffer.LAIR_BAIT.name())));
    }

    /** 1-1 전투 중에 덱을 5장으로 줄인 뒤 이벤트 칸에 도착한다. */
    private static Run smallDeckBefore(NodeKind kind) {
        var players = List.of(new PlayerEntry("가", Character.USAGI, true));
        var nodes = MAP.nodes().stream().map(node -> node.id().equals("2-1") ? new MapNode("2-1", kind, null) : node)
                .toList();
        var run = new Run(players, new RunMap(nodes, MAP.edges()), new Random(1));
        accepted(run.start());
        accepted(run.vote("가", "1-1"));
        run.player("가").deck().subList(0, 5).forEach(card -> run.player("가").removeCard(card.id()));
        win(run);
        assertEquals(RunPhase.EVENT, run.phase());
        return run;
    }

    @Test
    void trainingFocusIsAFreeChoiceAndSparPaysForTwoRandomUpgrades() {
        var focus = arriving(NodeKind.TRAINING, "가");
        accepted(focus.vote("가", TeamOffer.TRAINING_FOCUS.name()));
        assertEquals(RunPhase.UPGRADE, focus.phase());
        assertEquals(30, focus.player("가").hp());
        String card = focus.player("가").deck().getFirst().id();
        accepted(focus.choose("가", card));
        assertTrue(focus.player("가").deck().stream().anyMatch(item -> item.id().equals(card) && item.card().upgraded()));

        var spar = arriving(NodeKind.TRAINING, "가");
        long before = upgraded(spar, "가");
        accepted(spar.vote("가", TeamOffer.TRAINING_SPAR.name()));
        assertEquals(26, spar.player("가").hp());
        assertEquals(before + 2, upgraded(spar, "가"));
        assertEquals(RunPhase.BATTLE, spar.phase());
    }

    @Test
    void libraryStudyGivesARewardAndCopyDuplicatesOwnCard() {
        var study = arriving(NodeKind.LIBRARY, "가");
        accepted(study.vote("가", TeamOffer.LIBRARY_STUDY.name()));
        assertEquals(RunPhase.REWARD, study.phase());
        assertEquals(30, study.player("가").hp());

        var copy = arriving(NodeKind.LIBRARY, "가");
        var out = accepted(copy.vote("가", TeamOffer.LIBRARY_COPY.name()));
        assertEquals(27, copy.player("가").hp());
        var choices = ChoiceOption.decodeList(field(last(out, MessageType.CHOICES), Message.OPTIONS));
        assertEquals(3, choices.size());
        var deckCards = copy.player("가").deck().stream().map(Card::card).toList();
        assertTrue(choices.stream().allMatch(option -> deckCards.contains(option.card())));
        var target = choices.getFirst();
        long sameBefore = deckCards.stream().filter(target.card()::equals).count();
        accepted(copy.choose("가", target.id()));
        assertEquals(sameBefore + 1, copy.player("가").deck().stream().map(Card::card).filter(target.card()::equals).count());
    }

    @Test
    void mysteryBoxPryGainsACardAndOpenEitherHealsOrHurts() {
        var pry = arriving(NodeKind.MYSTERY_BOX, "가");
        var out = accepted(pry.vote("가", TeamOffer.BOX_PRY.name()));
        assertEquals(29, pry.player("가").hp());
        assertEquals(11, pry.player("가").deck().size());
        assertEquals(1, logs(out, "GAIN").size());

        Set<Integer> results = new HashSet<>();
        for (long seed = 1; seed <= 20; seed++) {
            var open = arriving(NodeKind.MYSTERY_BOX, seed, "가");
            open.player("가").setHp(15);
            accepted(open.vote("가", TeamOffer.BOX_OPEN.name()));
            int hp = open.player("가").hp();
            assertTrue(hp == 21 || hp == 12, "HP " + hp);
            results.add(hp);
        }
        assertEquals(Set.of(12, 21), results);
    }

    @Test
    void elderTeaHealsOnlyTheWoundedAndAdviceRemovesForFree() {
        var tea = arriving(NodeKind.ELDER, "가", "나");
        tea.player("가").setHp(15);
        tea.player("나").setHp(16);
        accepted(tea.vote("가", TeamOffer.ELDER_TEA.name()));
        accepted(tea.vote("나", TeamOffer.ELDER_TEA.name()));
        assertEquals(25, tea.player("가").hp());
        assertEquals(16, tea.player("나").hp());

        var advice = arriving(NodeKind.ELDER, "가");
        accepted(advice.vote("가", TeamOffer.ELDER_ADVICE.name()));
        assertEquals(RunPhase.REMOVE, advice.phase());
        assertEquals(30, advice.player("가").hp());
        String card = advice.player("가").deck().getFirst().id();
        accepted(advice.choose("가", card));
        assertEquals(9, advice.player("가").deck().size());
        assertEquals(RunPhase.BATTLE, advice.phase());
    }

    @Test
    void lockedOffersAreRejectedAndTimeoutPicksTheFirstAvailable() {
        var run = smallDeckBefore(NodeKind.ELDER);
        assertEquals(TeamOffer.ELDER_TEA.name(), field(run.snapshot(0), Message.OPTIONS));
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.vote("가", TeamOffer.ELDER_ADVICE.name())));
        accepted(run.timeout(run.timerSeq()));
        assertEquals(RunPhase.BATTLE, run.phase());
        assertEquals(5, run.player("가").deck().size());
    }
}
