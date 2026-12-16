package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 004 FR-023: 강화된 카드는 강화 효과로 처리한다. */
class EffectResolverUpgradeTest {

    private static final String M = "@MONSTER";

    private BattlePlayer user;
    private BattlePlayer ally;
    private Monster monster;

    @BeforeEach
    void setUp() {
        user = new BattlePlayer("태식", Character.USAGI, new CardPile(List.of(), new Random(1)));
        ally = new BattlePlayer("지용", Character.CHIIKAWA, new CardPile(List.of(), new Random(1)));
        monster = Monster.forPlayers(2);
    }

    private static CardRef upgraded(CardKind kind) {
        return new CardRef(kind, true);
    }

    @Test
    void 콩_강화는_피해_8() {
        assertEquals(List.of(new EffectEntry(M, "DAMAGE", 8)),
                EffectResolver.resolve(upgraded(CardKind.KONG), user, List.of(), monster));
        assertEquals(77, monster.hp());
    }

    @Test
    void 연타_강화는_한_번에_4씩_두_번() {
        assertEquals(List.of(new EffectEntry(M, "DAMAGE", 4), new EffectEntry(M, "DAMAGE", 4)),
                EffectResolver.resolve(upgraded(CardKind.COMBO), user, List.of(), monster));
    }

    @Test
    void 우라_강화는_기력_2를_얻고_HP_1을_잃는다() {
        user.setEnergy(1);
        assertEquals(List.of(new EffectEntry("태식", "ENERGY", 2), new EffectEntry("태식", "LOSE_HP", 1)),
                EffectResolver.resolve(upgraded(CardKind.URA), user, List.of(), monster));
        assertEquals(3, user.energy());
        assertEquals(29, user.hp());
    }

    @Test
    void 울먹_펀치_강화는_피해_7과_자신_보호막_6() {
        assertEquals(List.of(new EffectEntry(M, "DAMAGE", 7), new EffectEntry("태식", "SHIELD", 6)),
                EffectResolver.resolve(upgraded(CardKind.TEARY_PUNCH), user, List.of(), monster));
        assertEquals(6, user.shield());
    }

    @Test
    void 막기_강화는_아군에게_보호막_9() {
        assertEquals(List.of(new EffectEntry("지용", "SHIELD", 9)),
                EffectResolver.resolve(upgraded(CardKind.GUARD), user, List.of(ally), monster));
    }

    @Test
    void 강화_안_된_카드는_그대로이다() {
        assertEquals(EffectResolver.resolve(CardKind.KONG, user, List.of(), Monster.forPlayers(2)),
                EffectResolver.resolve(CardRef.of(CardKind.KONG), user, List.of(), monster));
    }
}
