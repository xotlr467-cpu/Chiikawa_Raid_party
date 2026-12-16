package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 017 신규 카드: 뽑기, 다음 공격, 다음 턴 기력, 소멸. */
class NewCardEffectsTest {

    private static final String M = "@MONSTER";

    private BattlePlayer user;
    private BattlePlayer ally;
    private Monster monster;

    private static List<Card> deck(CardKind kind, int count) {
        List<Card> cards = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            cards.add(new Card("c" + i, kind));
        }
        return cards;
    }

    private static BattlePlayer player(String nickname, Character character, List<Card> cards) {
        return new BattlePlayer(nickname, character, new CardPile(cards, new Random(1)));
    }

    private static EffectEntry effect(String target, String kind, int amount) {
        return new EffectEntry(target, kind, amount);
    }

    @BeforeEach
    void setUp() {
        user = player("태식", Character.HACHIWARE, deck(CardKind.KONG, 20));
        ally = player("지용", Character.CHIIKAWA, List.of());
        monster = Monster.forPlayers(2);
    }

    @Test
    void 기본_공격_카드() {
        assertEquals(List.of(effect(M, "DAMAGE", 7)), EffectResolver.resolve(CardKind.STRIKE, user, List.of(), monster));
        assertEquals(List.of(effect(M, "DAMAGE", 2), effect(M, "DAMAGE", 2), effect(M, "DAMAGE", 2)),
                EffectResolver.resolve(CardKind.URYAYA, user, List.of(), monster));
        assertEquals(5, EffectResolver.resolve(CardKind.SPIN, user, List.of(), monster).size());
        assertEquals(6, EffectResolver.resolve(CardKind.FINISH, user, List.of(), monster).size());
        assertEquals(85 - 7 - 6 - 15 - 30, monster.hp());
    }

    @Test
    void 폭주는_HP_4를_잃고_피해_13() {
        assertEquals(List.of(effect("태식", "LOSE_HP", 4), effect(M, "DAMAGE", 13)),
                EffectResolver.resolve(CardKind.FRENZY, user, List.of(), monster));
        assertEquals(31, user.hp());
    }

    @Test
    void 회복_보호막_카드() {
        ally.setHp(10);
        assertEquals(List.of(effect("지용", "HEAL", 5)), EffectResolver.resolve(CardKind.RICE_BALL, user, List.of(ally), monster));
        assertEquals(List.of(effect("지용", "SHIELD", 12)), EffectResolver.resolve(CardKind.PROTECT, user, List.of(ally), monster));
        user.setHp(20);
        assertEquals(List.of(effect("태식", "HEAL", 4), effect("지용", "HEAL", 4)),
                EffectResolver.resolve(CardKind.TEARS, user, List.of(user, ally), monster));
        assertEquals(List.of(effect("태식", "HEAL", 6), effect("지용", "HEAL", 6),
                        effect("태식", "SHIELD", 8), effect("지용", "SHIELD", 8)),
                EffectResolver.resolve(CardKind.HEART, user, List.of(user, ally), monster));
        assertEquals(List.of(effect("태식", "BUFF", 4), effect("지용", "BUFF", 4)),
                EffectResolver.resolve(CardKind.SONG, user, List.of(user, ally), monster));
    }

    @Test
    void 카드_뽑기는_손패에_더한다() {
        user.startTurn();
        assertEquals(List.of(effect("태식", "SHIELD", 5), effect("태식", "DRAW", 1)),
                EffectResolver.resolve(CardKind.COURAGE, user, List.of(user), monster));
        assertEquals(6, user.pile().hand().size());
        assertEquals(List.of(effect("태식", "DRAW", 2)), EffectResolver.resolve(CardKind.PLAN, user, List.of(user), monster));
        assertEquals(8, user.pile().hand().size());
    }

    @Test
    void 카드_뽑기는_한_차례에_4장까지() {
        user.startTurn();
        EffectResolver.resolve(CardKind.PLAN, user, List.of(user), monster);
        EffectResolver.resolve(CardKind.PLAN, user, List.of(user), monster);
        assertEquals(List.of(), EffectResolver.resolve(CardKind.PLAN, user, List.of(user), monster));
        assertEquals(5 + BattlePlayer.MAX_EXTRA_DRAWS_PER_TURN, user.pile().hand().size());
        user.endTurn();
        user.startTurn();
        assertEquals(List.of(effect("태식", "DRAW", 2)), EffectResolver.resolve(CardKind.PLAN, user, List.of(user), monster));
    }

    @Test
    void 집중_공격은_다음_공격에_3을_더하고_한_번_쓰면_사라진다() {
        assertEquals(List.of(effect(M, "DAMAGE", 10), effect("태식", "NEXT_ATTACK", 3)),
                EffectResolver.resolve(CardKind.FOCUS, user, List.of(), monster));
        assertEquals(3, user.nextAttackBonus());
        assertEquals(user.buff() + 3, user.toEntry().buff());
        assertEquals(List.of(effect(M, "DAMAGE", 10)), EffectResolver.resolve(CardKind.STRIKE, user, List.of(), monster));
        assertEquals(0, user.nextAttackBonus());
        assertEquals(List.of(effect(M, "DAMAGE", 7)), EffectResolver.resolve(CardKind.STRIKE, user, List.of(), monster));
    }

    @Test
    void 다음_공격_보너스는_여러_번_때리면_매번_더한다() {
        user.setNextAttackBonus(5);
        assertEquals(List.of(effect(M, "DAMAGE", 7), effect(M, "DAMAGE", 7), effect(M, "DAMAGE", 7)),
                EffectResolver.resolve(CardKind.URYAYA, user, List.of(), monster));
        assertEquals(0, user.nextAttackBonus());
    }

    @Test
    void 우정의_힘은_다음_턴에_기력을_준다() {
        user.startTurn();
        assertEquals(List.of(effect("태식", "ENERGY_NEXT", 1), effect("지용", "ENERGY_NEXT", 1),
                        effect("태식", "NEXT_ATTACK", 5), effect("지용", "NEXT_ATTACK", 5)),
                EffectResolver.resolve(CardKind.FRIENDSHIP, user, List.of(user, ally), monster));
        assertEquals(3 + BattlePlayer.HACHIWARE_FIRST_TURN_ENERGY, user.energy(),
                "이번 차례 기력은 그대로 (021 하치와레 첫 차례 +1 포함)");
        ally.startTurn();
        assertEquals(4, ally.energy());
        ally.endTurn();
        ally.startTurn();
        assertEquals(3, ally.energy(), "한 번만 받는다");
        assertEquals(5, ally.nextAttackBonus());
    }

    @Test
    void 강화해도_뽑기와_다음_턴_기력은_그대로() {
        assertEquals("카드 2장 뽑기", new CardRef(CardKind.PLAN, 3).description());
        assertEquals("아군 전원 다음 턴 기력 +1, 다음 공격 +9", new CardRef(CardKind.FRIENDSHIP, 3).description());
        assertEquals("피해 13, 자신 다음 공격 +5", new CardRef(CardKind.FOCUS, 2).description());
    }

    @Test
    void 신규_카드는_시작_덱에_없고_보상_후보에만_있다() {
        List<CardKind> added = List.of(CardKind.RICE_BALL, CardKind.COURAGE, CardKind.TEARS, CardKind.PROTECT,
                CardKind.HEART, CardKind.PLAN, CardKind.STRIKE, CardKind.SONG, CardKind.FOCUS, CardKind.FRIENDSHIP,
                CardKind.CARROT, CardKind.URYAYA, CardKind.SPIN, CardKind.FRENZY, CardKind.FINISH);
        for (Character character : Character.values()) {
            for (CardKind kind : added) {
                assertEquals(false, StartingDecks.of(character).contains(kind), character + " " + kind);
            }
        }
        assertEquals(15, added.stream().filter(kind ->
                java.util.Arrays.stream(Character.values()).anyMatch(c -> CardKind.pool(c).contains(kind))).count());
    }

    @Test
    void 당근은_쓰면_소멸하고_무한히_뽑지_않는다() {
        Seat seat = new Seat("태식", Character.USAGI, 30, 30, deck(CardKind.CARROT, 10), true);
        Battle battle = new Battle(List.of(seat), MonsterKind.DEKATSUYO, new Random(3));
        battle.start();
        BattlePlayer me = battle.player("태식");
        for (int i = 0; i < 6; i++) {
            String id = me.pile().hand().get(0).id();
            assertInstanceOf(BattleResult.Accepted.class, battle.play("태식", id, null));
        }
        assertEquals(6, me.pile().exhaustedSize());
        assertEquals(0, me.pile().discardSize());
        assertEquals(5 - 6 + BattlePlayer.MAX_EXTRA_DRAWS_PER_TURN, me.pile().hand().size());
        assertEquals(10 - 6 - me.pile().hand().size(), me.pile().deckSize());
    }
}
