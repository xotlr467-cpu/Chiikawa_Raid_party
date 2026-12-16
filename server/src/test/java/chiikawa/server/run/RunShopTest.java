package chiikawa.server.run;

import static chiikawa.server.run.RunFixtures.accepted;
import static chiikawa.server.run.RunFixtures.field;
import static chiikawa.server.run.RunFixtures.last;
import static chiikawa.server.run.RunFixtures.rejected;
import static chiikawa.server.run.RunFixtures.win;
import static chiikawa.server.run.RunFixtures.winBattle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.ShopActions;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.server.run.RunResult.Outgoing;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** 014 상점: 승리 골드, 카드 한 장 구매 또는 무료 지나가기, 서버 검증과 마감. */
class RunShopTest {

    /** 1-1 전투 → 2-1 상점 → 3-1 중간보스 → 4-1 전투 → 5-1 최종보스. 길이 하나라 투표가 없다. */
    private static final RunMap MAP = new RunMap(List.of(
            new MapNode("1-1", NodeKind.BATTLE, MonsterKind.GOBLIN),
            new MapNode("2-1", NodeKind.SHOP, null),
            new MapNode("3-1", NodeKind.MID_BOSS, MonsterKind.DEKATSUYO),
            new MapNode("4-1", NodeKind.BATTLE, MonsterKind.GOBLIN),
            new MapNode("5-1", NodeKind.FINAL_BOSS, MonsterKind.ANOKO)), List.of(
            new MapEdge("1-1", "2-1"), new MapEdge("2-1", "3-1"),
            new MapEdge("3-1", "4-1"), new MapEdge("4-1", "5-1")));

    private static Run run(String... nicknames) {
        List<PlayerEntry> players = new ArrayList<>();
        for (String nickname : nicknames) {
            players.add(new PlayerEntry(nickname, Character.USAGI, true));
        }
        Run run = new Run(players, MAP, new Random(1));
        run.start();
        return run;
    }

    /** 1-1을 이기고 보상을 건너뛰어 상점에 들어간다. */
    private static List<Outgoing> toShop(Run run) {
        List<Outgoing> out = win(run);
        assertEquals(RunPhase.SHOP, run.phase());
        return out;
    }

    private static Message shopChoices(List<Outgoing> out, String nickname) {
        return out.stream().filter(item -> nickname.equals(item.to()) && item.message().type() == MessageType.CHOICES)
                .map(Outgoing::message).reduce((a, b) -> b).orElseThrow();
    }

    private static List<String> events(List<Outgoing> out) {
        return out.stream().map(Outgoing::message).filter(message -> message.type() == MessageType.RUN_LOG)
                .map(message -> field(message, Message.EVENT) + ":" + field(message, Message.TARGET)).toList();
    }

    @Test
    void 전투에서_이기면_연결된_사람마다_골드를_받는다() {
        Run run = run("가", "나");
        List<Outgoing> out = winBattle(run);
        assertEquals(List.of("GOLD:가", "GOLD:나"), events(out));
        Message gold = out.stream().map(Outgoing::message).filter(message -> message.type() == MessageType.RUN_LOG)
                .findFirst().orElseThrow();
        assertEquals(String.valueOf(Shop.BATTLE_GOLD), field(gold, Message.VALUE));
        assertEquals(Shop.BATTLE_GOLD, run.gold("가"));
        assertEquals(Shop.BATTLE_GOLD, run.gold("나"));
    }

    @Test
    void 중간보스는_더_많은_골드를_준다() {
        Run run = run("가");
        toShop(run);
        accepted(run.choose("가", Message.SKIP));
        assertEquals(RunPhase.BATTLE, run.phase());
        winBattle(run);
        assertEquals(Shop.BATTLE_GOLD + Shop.MID_BOSS_GOLD, run.gold("가"));
    }

    @Test
    void 상점에_들어가면_사람마다_후보_가격_잔액을_보낸다() {
        Run run = run("가", "나");
        List<Outgoing> out = toShop(run);

        Message state = last(out, MessageType.RUN_STATE);
        assertEquals("SHOP", field(state, Message.PHASE));
        assertEquals("2-1", field(state, Message.NODE));
        assertEquals("가,나", field(state, Message.WAITING));
        assertEquals(String.valueOf(Run.CHOICE_LIMIT_MS), field(state, Message.TIME_LEFT_MS));
        assertEquals(Run.CHOICE_LIMIT_MS, run.timerLimitMs());
        for (String nickname : List.of("가", "나")) {
            Message choices = shopChoices(out, nickname);
            assertEquals("SHOP", field(choices, Message.KIND));
            List<ChoiceOption> options = ChoiceOption.decodeList(field(choices, Message.OPTIONS));
            List<Integer> prices = RunEntries.decodePrices(field(choices, Message.PRICES));
            assertEquals(3, options.size());
            assertEquals(options.stream().map(option -> Shop.price(option.card())).toList(), prices);
            assertEquals(String.valueOf(Shop.BATTLE_GOLD), field(choices, Message.GOLD));
        }
    }

    @Test
    void 한_장을_사면_골드가_줄고_덱에_더해진다() {
        Run run = run("가");
        List<Outgoing> out = toShop(run);
        run.player("가").addGold(100);
        ChoiceOption first = ChoiceOption.decodeList(field(shopChoices(out, "가"), Message.OPTIONS)).getFirst();
        int price = Shop.price(first.card());
        int deck = run.player("가").deck().size();

        out = accepted(run.choose("가", first.id()));

        Message buy = out.getFirst().message();
        assertEquals("BUY", field(buy, Message.EVENT));
        assertEquals("가", field(buy, Message.TARGET));
        assertEquals(first.card().key() + ":" + price, field(buy, Message.VALUE));
        assertEquals(MessageType.DECK, out.get(1).message().type());
        assertEquals(Shop.BATTLE_GOLD + 100 - price, run.gold("가"));
        assertEquals(deck + 1, run.player("가").deck().size());
        assertEquals(first.card(), run.player("가").deck().getLast().card());
        // 모두 골랐으므로 다음 칸(3-1 중간보스) 전투로 간다.
        assertEquals(RunPhase.BATTLE, run.phase());
    }

    @Test
    void 골드가_모자라면_거절하고_무료로_지나갈_수_있다() {
        Run run = run("가", "나");
        toShop(run);
        run.player("가").spendGold(run.gold("가"));
        int deck = run.player("가").deck().size();

        assertEquals(RejectCode.NOT_ENOUGH_GOLD, rejected(run.choose("가", "r1")));
        assertEquals(RunPhase.SHOP, run.phase());
        assertTrue(field(run.snapshot(0), Message.WAITING).contains("가"), "거절된 사람은 아직 고르는 중이다");

        List<Outgoing> out = accepted(run.choose("가", Message.SKIP));
        assertEquals("SKIP:가", events(out).getFirst());
        assertEquals(0, run.gold("가"));
        assertEquals(deck, run.player("가").deck().size());
        assertEquals(RejectCode.ALREADY_CHOSEN, rejected(run.choose("가", "r1")));
    }

    @Test
    void 없는_후보나_상점_밖의_선택은_거절한다() {
        Run run = run("가");
        assertEquals(RejectCode.NOT_CHOOSING, rejected(run.choose("가", "r1")));
        toShop(run);
        run.player("가").addGold(100);
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", "r4")));
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", "c1")));
        assertEquals(RejectCode.NOT_VOTING, rejected(run.vote("가", "3-1")));
        assertEquals(RejectCode.NOT_IN_BATTLE, rejected(run.endTurn("가")));
    }

    @Test
    void 마감까지_안_고른_사람은_지나간다() {
        Run run = run("가", "나");
        toShop(run);
        run.player("가").addGold(100);
        accepted(run.choose("가", "r1"));
        long seq = run.timerSeq();

        assertTrue(accepted(run.timeout(seq - 1)).isEmpty(), "늦게 온 마감은 무시한다");
        List<Outgoing> out = accepted(run.timeout(seq));

        assertEquals(Message.runLog(RunEntries.LogEvent.SKIP, "나", ""), out.getFirst().message());
        assertEquals(Shop.BATTLE_GOLD, run.gold("나"));
        assertEquals(RunPhase.BATTLE, run.phase());
    }

    @Test
    void 상점_중_끊기면_남은_사람이_다_골랐을_때_넘어간다() {
        Run run = run("가", "나");
        toShop(run);
        accepted(run.choose("가", Message.SKIP));
        accepted(run.leave("나"));
        assertEquals(RunPhase.BATTLE, run.phase());
    }

    @Test
    void 가격은_등급과_강화로_정한다() {
        for (CardKind kind : CardKind.values()) {
            int base = switch (kind.rarity()) {
                case BASIC -> Shop.BASIC_PRICE;
                case RARE -> Shop.RARE_PRICE;
                case LEGENDARY -> Shop.LEGENDARY_PRICE;
            };
            assertEquals(base, Shop.price(CardRef.of(kind)));
            assertEquals(base + Shop.UPGRADE_EXTRA, Shop.price(new CardRef(kind, true)));
        }
        assertEquals(Shop.BATTLE_GOLD, Shop.goldFor(NodeKind.BATTLE));
        assertEquals(Shop.MID_BOSS_GOLD, Shop.goldFor(NodeKind.MID_BOSS));
        assertEquals(0, Shop.goldFor(NodeKind.FINAL_BOSS));
    }

    @Test
    void 새로고침은_내_후보만_한번_교체하고_구매_기회를_남긴다() {
        Run run = run("가", "나");
        List<Outgoing> start = toShop(run);
        String old = field(shopChoices(start, "가"), Message.OPTIONS);
        Message refreshed = shopChoices(accepted(run.choose("가", ShopActions.REFRESH)), "가");
        assertEquals("true", field(refreshed, Message.REFRESHED));
        var cards = ChoiceOption.decodeList(field(refreshed, Message.OPTIONS));
        assertEquals(3, cards.size());
        assertTrue(cards.stream().noneMatch(candidate -> ChoiceOption.decodeList(old).stream()
                .anyMatch(previous -> previous.card().equals(candidate.card()))));
        assertEquals(refreshed, run.shopSnapshot("가").orElseThrow());
        var restored = run.reconnectSnapshot("가", 1000);
        assertTrue(restored.contains(refreshed));
        assertEquals(String.valueOf(run.gold("가")), restored.stream()
                .filter(m -> m.type() == MessageType.DECK).findFirst().orElseThrow().field(Message.GOLD).orElseThrow());
        assertEquals(shopChoices(start, "나"), run.shopSnapshot("나").orElseThrow());
        assertEquals(RejectCode.REFRESH_UNAVAILABLE, rejected(run.choose("가", ShopActions.REFRESH)));
        assertEquals(Shop.BATTLE_GOLD - ShopActions.REFRESH_PRICE, run.gold("가"));
        run.player("가").addGold(100);
        accepted(run.choose("가", "r1"));
        assertTrue(run.shopSnapshot("가").isEmpty());
        assertTrue(run.reconnectSnapshot("가", 500).stream().noneMatch(m -> m.type() == MessageType.CHOICES));
        assertEquals(RejectCode.ALREADY_CHOSEN, rejected(run.choose("가", ShopActions.REFRESH)));
    }

    @Test
    void 회복은_유효한_경우만_과금한다() {
        Run run = run("가", "나");
        toShop(run);
        RunPlayer player = run.player("가");
        player.setHp(1);
        assertEquals(RejectCode.NOT_ENOUGH_GOLD, rejected(run.choose("가", ShopActions.HEAL)));
        player.addGold(100);
        player.setHp(player.maxHp());
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", ShopActions.HEAL)));
        player.setHp(1);
        accepted(run.choose("가", ShopActions.HEAL));
        assertEquals(1 + player.maxHp() * 30 / 100, player.hp());
        assertEquals(Shop.BATTLE_GOLD + 100 - ShopActions.HEAL_PRICE, player.gold());
        assertEquals(RejectCode.ALREADY_CHOSEN, rejected(run.choose("가", ShopActions.HEAL)));
    }

    @Test
    void 지정한_카드만_제거하고_최소_덱_크기를_지킨다() {
        Run run = run("가", "나");
        toShop(run);
        RunPlayer player = run.player("가");
        player.addGold(100);
        String id = player.deck().getLast().id();
        int size = player.deck().size();
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("가", ShopActions.remove("c9999"))));
        accepted(run.choose("가", ShopActions.remove(id)));
        assertEquals(size - 1, player.deck().size());
        assertTrue(player.deck().stream().noneMatch(card -> card.id().equals(id)));
        assertEquals(Shop.BATTLE_GOLD + 100 - ShopActions.REMOVE_PRICE, player.gold());
        RunPlayer other = run.player("나");
        other.addGold(100);
        while (other.deck().size() > ShopActions.MIN_DECK_SIZE) other.removeCard(other.deck().getFirst().id());
        assertEquals(RejectCode.OPTION_INVALID, rejected(run.choose("나", ShopActions.remove(other.deck().getFirst().id()))));
        assertEquals(Shop.BATTLE_GOLD + 100, other.gold());
    }

    @Test
    void 팀_유물은_첫_한_명만_결제한다() {
        Run run = run("가", "나");
        String relic = field(shopChoices(toShop(run), "가"), Message.RELIC);
        run.player("가").addGold(Shop.BATTLE_GOLD);
        run.player("나").addGold(Shop.BATTLE_GOLD);
        List<Outgoing> out = accepted(run.choose("가", ShopActions.RELIC));
        assertEquals(relic, field(last(out, MessageType.RUN_STATE), Message.RELIC));
        assertTrue(shopChoices(out, "나").field(Message.RELIC).isEmpty());
        assertEquals(Shop.BATTLE_GOLD * 2 - ShopActions.RELIC_PRICE, run.gold("가"));
        assertEquals(RejectCode.RELIC_OWNED, rejected(run.choose("나", ShopActions.RELIC)));
        assertEquals(Shop.BATTLE_GOLD * 2, run.gold("나"));
        accepted(run.choose("나", Message.SKIP));
    }
}
