package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** 004: 판이 넘겨 준 시작값(Seat)과 몬스터 종류로 시작하는 전투. */
class BattleSeatTest {

    private static List<Card> deck(String prefix, CardKind kind, int count) {
        List<Card> cards = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            cards.add(new Card(prefix + i, kind));
        }
        return cards;
    }

    private static Seat seat(String nickname, int hp, List<Card> deck, boolean connected) {
        return new Seat(nickname, Character.USAGI, hp, 30, deck, connected);
    }

    private static BattleResult.Accepted accepted(BattleResult result) {
        return (BattleResult.Accepted) result;
    }

    private static Message state(BattleResult.Accepted result) {
        return result.toAll().getFirst();
    }

    private static List<BattlePlayerEntry> players(Message state) {
        return BattlePlayerEntry.decodeList(state.field(Message.PLAYERS).orElseThrow());
    }

    @Test
    void 지난_HP와_받은_덱으로_시작한다() {
        Battle battle = new Battle(List.of(seat("태식", 12, deck("c", CardKind.SCRATCH, 11), true)),
                MonsterKind.GOBLIN, new Random(1));
        BattleResult.Accepted start = accepted(battle.start());

        BattlePlayerEntry me = players(state(start)).getFirst();
        assertEquals(12, me.hp());
        assertEquals(30, me.maxHp());
        assertEquals(0, me.shield());
        assertEquals(0, me.buff());
        assertEquals(6, me.deckSize());
        List<HandCard> hand = HandCard.decodeList(start.hands().get("태식").field(Message.CARDS).orElseThrow());
        assertEquals(5, hand.size());
        assertTrue(hand.stream().allMatch(card -> card.id().matches("c([1-9]|1[01])")));
    }

    @Test
    void 몬스터_HP는_종류와_연결된_사람_수로_정한다() {
        Battle battle = new Battle(List.of(seat("가", 30, deck("a", CardKind.DODGE, 10), true),
                seat("나", 30, deck("b", CardKind.DODGE, 10), true),
                seat("다", 30, deck("d", CardKind.DODGE, 10), false)), MonsterKind.ANOKO, new Random(1));
        Message state = state(accepted(battle.start()));

        MonsterEntry monster = MonsterEntry.decode(state.field(Message.MONSTER).orElseThrow());
        assertEquals(new MonsterEntry("아노코", 145, 145, 0, 0, MonsterAction.ROAR), monster);
        assertEquals("ANOKO", state.field(Message.MONSTER_KIND).orElseThrow());
        assertEquals(MonsterKind.ANOKO, battle.monsterKind());
    }

    @Test
    void 끊긴_자리는_LEFT로_시작하고_차례를_받지_않는다() {
        Battle battle = new Battle(List.of(seat("가", 30, deck("a", CardKind.DODGE, 10), false),
                seat("나", 30, deck("b", CardKind.DODGE, 10), true)), MonsterKind.GOBLIN, new Random(1));
        BattleResult.Accepted start = accepted(battle.start());

        assertEquals("나", battle.currentTurn().orElseThrow());
        assertEquals("LEFT", players(state(start)).getFirst().state());
        assertFalse(start.hands().containsKey("가"));
    }

    @Test
    void HP가_0인_자리는_쓰러진_채로_시작한다() {
        Battle battle = new Battle(List.of(seat("가", 0, deck("a", CardKind.DODGE, 10), true),
                seat("나", 5, deck("b", CardKind.DODGE, 10), true)), MonsterKind.GOBLIN, new Random(1));
        BattleResult.Accepted start = accepted(battle.start());

        assertEquals("DOWN", players(state(start)).getFirst().state());
        assertEquals("나", battle.currentTurn().orElseThrow());
    }

    @Test
    void 싸울_수_있는_사람이_없으면_만들_수_없다() {
        assertThrows(IllegalArgumentException.class, () -> new Battle(
                List.of(seat("가", 0, deck("a", CardKind.DODGE, 10), true)), MonsterKind.GOBLIN, new Random(1)));
        assertThrows(IllegalArgumentException.class, () -> new Battle(List.of(), MonsterKind.GOBLIN, new Random(1)));
    }

    @Test
    void 끝난_뒤_자리마다_HP와_연결_상태를_돌려준다() {
        List<Card> deck = deck("c", CardKind.DODGE, 10);
        Battle battle = new Battle(List.of(seat("가", 30, deck, true), seat("나", 30, deck("d", CardKind.DODGE, 10), true)),
                MonsterKind.GOBLIN, new Random(1));
        battle.start();
        battle.player("가").setHp(17);
        battle.leave("나");

        List<Seat> seats = battle.seats();
        assertEquals(17, seats.get(0).hp());
        assertTrue(seats.get(0).connected());
        assertEquals(deck, seats.get(0).deck());
        assertFalse(seats.get(1).connected());
    }

    @Test
    void 강화된_카드는_강화_효과로_처리하고_기록에_더하기를_붙인다() {
        List<Card> deck = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            deck.add(new Card("c" + i, new CardRef(CardKind.SCRATCH, true)));
        }
        Battle battle = new Battle(List.of(seat("가", 30, deck, true)), MonsterKind.DEKATSUYO, new Random(1));
        BattleResult.Accepted start = accepted(battle.start());
        HandCard card = HandCard.decodeList(start.hands().get("가").field(Message.CARDS).orElseThrow()).getFirst();
        assertTrue(card.upgraded());

        BattleResult.Accepted played = accepted(battle.play("가", card.id(), null));
        Message log = played.logs().getFirst();
        assertEquals("SCRATCH+", log.field(Message.ACTION).orElseThrow());
        assertEquals(List.of(new EffectEntry("@MONSTER", "DAMAGE", 9)),
                EffectEntry.decodeList(log.field(Message.EFFECTS).orElseThrow()));
    }

    /** 덱이 피하기뿐이라 몬스터만 행동하게 하고, 행동마다 기록을 본다. */
    private static List<Message> monsterLogs(MonsterKind kind, int turns) {
        Battle battle = new Battle(List.of(seat("가", 30, deck("c", CardKind.DODGE, 10), true)), kind, new Random(1));
        battle.start();
        List<Message> logs = new ArrayList<>();
        for (int i = 0; i < turns; i++) {
            accepted(battle.endTurn("가")).logs().stream()
                    .filter(log -> log.field(Message.ACTOR).orElseThrow().equals("@MONSTER"))
                    .forEach(logs::add);
        }
        return logs;
    }

    private static List<EffectEntry> effects(Message log) {
        return EffectEntry.decodeList(log.field(Message.EFFECTS).orElseThrow());
    }

    @Test
    void 고블린는_물고_다음_공격을_키운다() {
        List<Message> logs = monsterLogs(MonsterKind.GOBLIN, 4);
        assertEquals(List.of("CLUB", "CLUB", "CACKLE", "CLUB"),
                logs.stream().map(log -> log.field(Message.ACTION).orElseThrow()).toList());
        assertEquals(List.of(new EffectEntry("가", "DAMAGE", 6)), effects(logs.get(0)));
        assertEquals(List.of(new EffectEntry("@MONSTER", "BUFF", 3)), effects(logs.get(2)));
        assertEquals(List.of(new EffectEntry("가", "DAMAGE", 9)), effects(logs.get(3)));
    }

    @Test
    void 키메라은_끌어당기고_숨는다() {
        List<Message> logs = monsterLogs(MonsterKind.CHIMERA, 2);
        assertEquals(List.of(new EffectEntry("가", "DAMAGE", 7)), effects(logs.get(0)));
        assertEquals(List.of(new EffectEntry("@MONSTER", "SHIELD", 8)), effects(logs.get(1)));
    }

    @Test
    void 아노코는_포효_뒤_내려치기와_땅울림을_한다() {
        List<Message> logs = monsterLogs(MonsterKind.ANOKO, 3);
        assertEquals(List.of(new EffectEntry("@MONSTER", "SHIELD", 15), new EffectEntry("@MONSTER", "BUFF", 4)),
                effects(logs.get(0)));
        assertEquals(List.of(new EffectEntry("가", "DAMAGE", 18)), effects(logs.get(1)));
        assertEquals(MessageType.BATTLE_LOG, logs.get(2).type());
        assertEquals("QUAKE", logs.get(2).field(Message.ACTION).orElseThrow());
    }
}
