package chiikawa.common.protocol;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.BattleEntries.*;

class BattleEntriesTest {
    @Test void contractExamplesRoundTrip() {
        var monster = new MonsterEntry("큰괴물",80,80,0,0,MonsterAction.PUNCH);
        assertEquals("큰괴물:80:80:0:0:PUNCH", monster.encode());
        assertEquals(monster, MonsterEntry.decode(monster.encode()));
        var player = new BattlePlayerEntry("태식",Character.USAGI,30,30,0,0,3,5,5,0,"ALIVE");
        assertEquals("태식:USAGI:30:30:0:0:3:5:5:0:ALIVE", player.encode());
        assertEquals(player, BattlePlayerEntry.decode(player.encode()));
        var hands = List.of(new HandCard("c1",CardKind.COMBO),new HandCard("c3",CardKind.SCRATCH));
        assertEquals("c1:COMBO,c3:SCRATCH", HandCard.encodeList(hands));
        assertEquals(hands, HandCard.decodeList(HandCard.encodeList(hands)));
        var effects = List.of(new EffectEntry("@MONSTER","DAMAGE",3),new EffectEntry("태식","BLOCKED",6));
        assertEquals("@MONSTER:DAMAGE:3,태식:BLOCKED:6", EffectEntry.encodeList(effects));
        assertEquals(effects, EffectEntry.decodeList(EffectEntry.encodeList(effects)));
        var players = List.of(player,new BattlePlayerEntry("지용",Character.CHIIKAWA,40,40,0,0,0,0,10,0,"ALIVE"));
        assertEquals(players, BattlePlayerEntry.decodeList(BattlePlayerEntry.encodeList(players)));
        assertEquals("@MONSTER", BattleEntries.MONSTER_TARGET);
    }
    @Test void emptyListsRoundTrip() {
        assertEquals("",HandCard.encodeList(List.of()));
        assertEquals(List.of(),HandCard.decodeList(""));
        assertEquals("",EffectEntry.encodeList(List.of()));
        assertEquals(List.of(),EffectEntry.decodeList(""));
        assertEquals("",BattlePlayerEntry.encodeList(List.of()));
        assertEquals(List.of(),BattlePlayerEntry.decodeList(""));
    }
    @Test void malformedFieldsAreRejected() {
        for (String text:List.of("큰괴물:80", "큰괴물:x:80:0:0:PUNCH", "큰괴물:80:80:0:0:UNKNOWN"))
            assertThrows(IllegalArgumentException.class,()->MonsterEntry.decode(text));
        for (String text:List.of("태식:USAGI:30", "태식:USAGI:x:30:0:0:3:5:5:0:ALIVE", "태식:USAGI:30:30:0:0:3:5:5:0:ALIVE:extra"))
            assertThrows(IllegalArgumentException.class,()->BattlePlayerEntry.decode(text));
        for (String text:List.of("c1", "c1:UNKNOWN", "c1:COMBO,"))
            assertThrows(IllegalArgumentException.class,()->HandCard.decodeList(text));
        for (String text:List.of("태식:DAMAGE", "태식:DAMAGE:x"))
            assertThrows(IllegalArgumentException.class,()->EffectEntry.decode(text));
    }
}
