package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.model.TeamOffer;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.server.battle.BattleTestAccess;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RunVarietyTest {
    private static Run withNode(String id, NodeKind kind, String... names) {
        return withNode(1, id, kind, names);
    }

    private static Run withNode(long seed, String id, NodeKind kind, String... names) {
        var players = Arrays.stream(names).map(name -> new PlayerEntry(name, Character.USAGI, true)).toList();
        var nodes = MAP.nodes().stream().map(node -> node.id().equals(id) ? new MapNode(id, kind, null) : node).toList();
        var run = new Run(players, new RunMap(nodes, MAP.edges()), new Random(seed));
        accepted(run.start());
        for (String name : names) accepted(run.vote(name, "1-1"));
        return run;
    }

    @Test
    void deckCampRemovesOnePrivateCardAndPaysOnce() {
        var run = withNode("2-1", NodeKind.DECK_CAMP, "가", "나");
        win(run);
        assertEquals(RunPhase.EVENT, run.phase());
        accepted(run.vote("가", TeamOffer.REMOVE.name()));
        accepted(run.vote("나", TeamOffer.REMOVE.name()));
        assertEquals(RunPhase.REMOVE, run.phase());
        assertEquals(29, run.player("가").hp());
        String mine = run.player("가").deck().getFirst().id();
        String theirs = run.player("나").deck().getFirst().id();
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", theirs)));
        var result = accepted(run.choose("가", mine));
        var deck = result.stream().filter(item -> item.message().type() == MessageType.DECK).findFirst().orElseThrow();
        assertEquals("가", deck.to());
        assertEquals(9, HandCard.decodeList(field(deck.message(), Message.CARDS)).size());
        assertFalse(run.player("가").deck().stream().anyMatch(card -> card.id().equals(mine)));
        assertEquals(10, run.player("나").deck().size());
        assertEquals(RejectCode.ALREADY_CHOSEN, rejected(run.choose("가", mine)));
        accepted(run.choose("나", Message.SKIP));
        assertEquals(RunPhase.BATTLE, run.phase());
        assertEquals(29, run.player("가").hp());
    }

    @Test
    void deckCampLocksIfAnybodyWouldFallOrHasOnlyFiveCards() {
        var low = withNode("2-1", NodeKind.DECK_CAMP, "가");
        BattleTestAccess.setPlayerHp(low.battle(), "가", 1);
        win(low);
        assertEquals(TeamOffer.CAMP_SKIP.name(), field(low.snapshot(0), Message.OPTIONS));
        assertEquals(RejectCode.OPTION_INVALID, rejected(low.vote("가", TeamOffer.REMOVE.name())));
        accepted(low.timeout(low.timerSeq()));
        assertEquals(1, low.player("가").hp());

        var small = withNode("2-1", NodeKind.DECK_CAMP, "가");
        small.player("가").deck().subList(0, 5).forEach(card -> small.player("가").removeCard(card.id()));
        win(small);
        assertEquals(TeamOffer.CAMP_SKIP.name(), field(small.snapshot(0), Message.OPTIONS));
    }

    @Test
    void ambushHasAnOptionalRewardBattleAndKeepsTheSameRoute() {
        var bypass = withNode("2-1", NodeKind.AMBUSH, "가");
        win(bypass);
        accepted(bypass.vote("가", TeamOffer.AMBUSH_SKIP.name()));
        assertEquals(MonsterKind.DEKATSUYO, bypass.battle().monsterKind());

        var fight = withNode("2-1", NodeKind.AMBUSH, "가");
        win(fight);
        accepted(fight.vote("가", TeamOffer.AMBUSH_FIGHT.name()));
        assertEquals(MonsterKind.GOBLIN, fight.battle().monsterKind());
        assertEquals("1-1,2-1", field(fight.snapshot(0), Message.PATH));
        assertEquals(RunPhase.REWARD, afterWinning(fight));
        accepted(fight.choose("가", Message.SKIP));
        assertEquals(MonsterKind.DEKATSUYO, fight.battle().monsterKind());
    }

    @Test
    void restRelicImprovesHealingAndIsSyncedAfterTheVote() {
        var run = withNode("4-2", NodeKind.REST, "가");
        win(run);
        BattleTestAccess.setPlayerHp(run.battle(), "가", 10);
        winBattle(run);
        accepted(run.choose("가", Message.SKIP));
        assertEquals(RunPhase.EVENT, run.phase());
        run.offerRelicsForTest(TeamOffer.RELIC_SHIELD, TeamOffer.RELIC_REST);
        assertEquals("RELIC_SHIELD,RELIC_REST", field(run.snapshot(0), Message.OPTIONS));
        accepted(run.vote("가", TeamOffer.RELIC_REST.name()));
        assertEquals(TeamOffer.RELIC_REST.name(), field(run.snapshot(0), Message.RELIC));
        accepted(run.vote("가", "4-2"));
        assertEquals(22, run.player("가").hp());
        assertEquals(TeamOffer.RELIC_REST.name(), field(run.snapshot(0), Message.RELIC));
    }

    @Test
    void shieldRelicGrantsProtectionToEachLivingAllyInNextBattle() {
        var run = withNode("4-2", NodeKind.REST, "가", "나");
        win(run);
        winBattle(run);
        accepted(run.choose("가", Message.SKIP));
        accepted(run.choose("나", Message.SKIP));
        run.offerRelicsForTest(TeamOffer.RELIC_SHIELD, TeamOffer.RELIC_REST);
        accepted(run.vote("가", TeamOffer.RELIC_SHIELD.name()));
        accepted(run.vote("나", TeamOffer.RELIC_SHIELD.name()));
        accepted(run.vote("가", "4-1"));
        var start = last(accepted(run.vote("나", "4-1")), MessageType.BATTLE_STATE);
        var players = BattlePlayerEntry.decodeList(field(start, Message.PLAYERS));
        assertEquals(List.of(3, 3), players.stream().map(BattlePlayerEntry::shield).toList());
        var next = last(accepted(run.endTurn("가")), MessageType.BATTLE_STATE);
        assertEquals(3, BattlePlayerEntry.decodeList(field(next, Message.PLAYERS)).getLast().shield());
    }

    @Test
    void relicVoteOffersTwoDifferentRandomRelicsFromTheWholePool() {
        assertEquals(10, TeamOffer.relics().size());
        Set<String> seen = new HashSet<>();
        for (long seed = 1; seed <= 30; seed++) {
            var run = atRelicVote(seed, NodeKind.REST, "가");
            List<String> options = List.of(field(run.snapshot(0), Message.OPTIONS).split(","));
            assertEquals(2, options.size());
            assertNotEquals(options.get(0), options.get(1));
            options.forEach(option -> assertTrue(TeamOffer.valueOf(option).isRelic(), option));
            seen.addAll(options);
            // 무투표 마감은 첫 후보를 고른다.
            accepted(run.timeout(run.timerSeq()));
            assertEquals(options.getFirst(), field(run.snapshot(0), Message.RELIC));
        }
        assertTrue(seen.size() > 2, "여러 판에서 다양한 유물이 나와야 합니다: " + seen);
    }

    @Test
    void whetstoneRemovesTheHpPriceOfUpgrading() {
        var run = atRelicVote(1, NodeKind.EVENT, "가");
        pick(run, TeamOffer.RELIC_WHETSTONE, "가");
        run.player("가").setHp(1);
        accepted(run.vote("가", "4-2"));
        assertTrue(field(run.snapshot(0), Message.OPTIONS).contains(TeamOffer.UPGRADE.name()));
        accepted(run.vote("가", TeamOffer.UPGRADE.name()));
        assertEquals(RunPhase.UPGRADE, run.phase());
        assertEquals(1, run.player("가").hp());
    }

    @Test
    void herbMapDoublesMerchantHerbs() {
        var run = atRelicVote(1, NodeKind.EVENT, "가");
        pick(run, TeamOffer.RELIC_HERB_MAP, "가");
        run.player("가").setHp(10);
        accepted(run.vote("가", "4-2"));
        accepted(run.vote("가", TeamOffer.HERBS.name()));
        assertEquals(19, run.player("가").hp());
    }

    @Test
    void tentAndDetourHealWhenTheTeamLeaves() {
        var camp = atRelicVote(1, NodeKind.DECK_CAMP, "가");
        pick(camp, TeamOffer.RELIC_TENT, "가");
        camp.player("가").setHp(10);
        accepted(camp.vote("가", "4-2"));
        accepted(camp.vote("가", TeamOffer.CAMP_SKIP.name()));
        assertEquals(14, camp.player("가").hp());

        var ambush = atRelicVote(1, NodeKind.AMBUSH, "가");
        pick(ambush, TeamOffer.RELIC_DETOUR, "가");
        ambush.player("가").setHp(10);
        accepted(ambush.vote("가", "4-2"));
        accepted(ambush.vote("가", TeamOffer.AMBUSH_SKIP.name()));
        assertEquals(14, ambush.player("가").hp());
    }

    @Test
    void herbPouchHealsSurvivorsAfterVictory() {
        var run = atRelicVote(1, NodeKind.REST, "가");
        pick(run, TeamOffer.RELIC_HERB_POUCH, "가");
        accepted(run.vote("가", "4-1"));
        BattleTestAccess.setPlayerHp(run.battle(), "가", 10);
        winBattle(run);
        assertEquals(RunPhase.REWARD, run.phase());
        assertEquals(13, run.player("가").hp());
    }

    @Test
    void bellRevivesDownedTeammateAtHalfHp() {
        var run = atRelicVote(1, NodeKind.REST, "가", "나");
        pick(run, TeamOffer.RELIC_BELL, "가", "나");
        accepted(run.vote("가", "4-1"));
        accepted(run.vote("나", "4-1"));
        BattleTestAccess.setPlayerHp(run.battle(), "나", 0);
        winBattle(run);
        assertEquals(run.player("나").maxHp() / 2, run.player("나").hp());
    }

    @Test
    void bannerShieldsOnlyBossBattles() {
        var run = atRelicVote(1, NodeKind.REST, "가");
        pick(run, TeamOffer.RELIC_BANNER, "가");
        var normal = last(accepted(run.vote("가", "4-1")), MessageType.BATTLE_STATE);
        assertEquals(0, BattlePlayerEntry.decodeList(field(normal, Message.PLAYERS)).getFirst().shield());
        var boss = last(win(run), MessageType.BATTLE_STATE);
        assertEquals(MonsterKind.ANOKO, run.battle().monsterKind());
        assertEquals(8, BattlePlayerEntry.decodeList(field(boss, Message.PLAYERS)).getFirst().shield());
    }

    @Test
    void acornRaisesMaxHpForTheRestOfTheRun() {
        var run = atRelicVote(1, NodeKind.REST, "가");
        run.player("가").setHp(10);
        pick(run, TeamOffer.RELIC_ACORN, "가");
        assertEquals(40, run.player("가").maxHp());
        assertEquals(20, run.player("가").hp());
        var start = last(accepted(run.vote("가", "4-1")), MessageType.BATTLE_STATE);
        var entry = BattlePlayerEntry.decodeList(field(start, Message.PLAYERS)).getFirst();
        assertEquals(40, entry.maxHp());
        assertEquals(20, entry.hp());
    }

    /** 1-1 → 2-1 휴식 → 3-1 중간보스를 이기고 보상을 건너뛰어 유물 투표에서 멈춘다. 4-2는 kind로 바꾼다. */
    private static Run atRelicVote(long seed, NodeKind kind, String... names) {
        var run = withNode(seed, "4-2", kind, names);
        win(run);
        winBattle(run);
        for (String name : names) accepted(run.choose(name, Message.SKIP));
        assertEquals(RunPhase.EVENT, run.phase());
        return run;
    }

    private static void pick(Run run, TeamOffer relic, String... names) {
        run.offerRelicsForTest(relic, relic == TeamOffer.RELIC_SHIELD ? TeamOffer.RELIC_REST : TeamOffer.RELIC_SHIELD);
        for (String name : names) accepted(run.vote(name, relic.name()));
        assertEquals(relic.name(), field(run.snapshot(0), Message.RELIC));
    }

    private static RunPhase afterWinning(Run run) {
        winBattle(run);
        return run.phase();
    }
}
