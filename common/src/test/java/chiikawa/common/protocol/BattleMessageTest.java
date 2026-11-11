package chiikawa.common.protocol;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.BattleEntries.*;

class BattleMessageTest {
    final MessageCodec codec = new MessageCodec();
    static final String MONSTER="큰괴물:80:80:0:0:PUNCH";
    static final String PLAYERS="태식:USAGI:30:30:0:0:3:5:5:0:ALIVE,지용:CHIIKAWA:40:40:0:0:0:0:10:0:ALIVE";
    @Test void everyContractExampleRoundTripsAndUnknownKeysAreIgnored() {
        for (String line:List.of("PLAY card=c7", "PLAY card=c12|target=지용", "END_TURN",
            "HAND cards=c1:COMBO,c3:SCRATCH,c5:COMBO,c8:DODGE,c9:URA", "HAND cards=",
            "BATTLE_STATE round=1|turn=태식|timeLeftMs=60000|result=ONGOING|monster="+MONSTER+"|players="+PLAYERS,
            "BATTLE_LOG actor=태식|action=COMBO|effects=@MONSTER:DAMAGE:3,@MONSTER:DAMAGE:3",
            "BATTLE_LOG actor=태식|action=DOWN|effects=", "BATTLE_END result=VICTORY", "BATTLE_END result=DEFEAT",
            "REJECT request=PLAY|code=NOT_YOUR_TURN|message=지금은 내 차례가 아닙니다")) {
            assertEquals(line,codec.encode(codec.decode(line)));
            assertEquals(line,codec.encode(codec.decode(line+(line.contains(" ")?"|":" ")+"future=ignored")));
        }
    }
    @Test void factoriesUseContractFieldOrderAndEmptyValues() {
        assertEquals("PLAY card=c7",codec.encode(Message.play("c7")));
        assertEquals("PLAY card=c12|target=지용",codec.encode(Message.play("c12","지용")));
        assertEquals("END_TURN",codec.encode(Message.endTurn()));
        assertEquals("HAND cards=",codec.encode(Message.hand(List.of())));
        assertEquals("BATTLE_LOG actor=태식|action=LEFT|effects=",codec.encode(Message.battleLog("태식","LEFT",List.of())));
        assertEquals("BATTLE_END result=VICTORY",codec.encode(Message.battleEnd("VICTORY")));
        var state=Message.battleState(1,"태식",60000,"ONGOING",MonsterEntry.decode(MONSTER),BattlePlayerEntry.decodeList(PLAYERS));
        assertEquals("BATTLE_STATE round=1|turn=태식|timeLeftMs=60000|result=ONGOING|monster="+MONSTER+"|players="+PLAYERS,codec.encode(state));
        var three=BattlePlayerEntry.decodeList(PLAYERS+",손님:HACHIWARE:35:35:0:0:0:0:10:0:ALIVE");
        String encoded=codec.encode(Message.battleState(1,"태식",60000,"ONGOING",MonsterEntry.decode(MONSTER),three));
        assertTrue(encoded.getBytes(StandardCharsets.UTF_8).length<=Protocol.MAX_LINE_BYTES);
        assertEquals(3,BattlePlayerEntry.decodeList(codec.decode(encoded).field(Message.PLAYERS).orElseThrow()).size());
        assertTrue(MessageType.PLAY.isFromClient()); assertTrue(MessageType.END_TURN.isFromClient());
        for (MessageType type:List.of(MessageType.HAND,MessageType.BATTLE_STATE,MessageType.BATTLE_LOG,MessageType.BATTLE_END))
            assertFalse(type.isFromClient());
    }

    @Test void allBattleFactoriesAndRejectionsMatchWireExamples() {
        assertEquals("HAND cards=c1:COMBO,c3:SCRATCH",codec.encode(Message.hand(HandCard.decodeList("c1:COMBO,c3:SCRATCH"))));
        assertEquals("BATTLE_LOG actor=@MONSTER|action=PUNCH|effects=태식:BLOCKED:6,태식:DAMAGE:2",
            codec.encode(Message.battleLog("@MONSTER","PUNCH",EffectEntry.decodeList("태식:BLOCKED:6,태식:DAMAGE:2"))));
        String[] codes={"NOT_IN_BATTLE","BATTLE_OVER","NOT_YOUR_TURN","CARD_NOT_IN_HAND","NOT_ENOUGH_ENERGY","TARGET_INVALID"};
        String[] messages={"아직 전투 중이 아닙니다","전투가 끝났습니다","지금은 내 차례가 아닙니다",
            "손패에 없는 카드입니다","기력이 부족합니다","대상을 다시 고르세요"};
        for(int i=0;i<codes.length;i++) {
            assertEquals("REJECT request=PLAY|code="+codes[i]+"|message="+messages[i],
                codec.encode(Message.reject(MessageType.PLAY,RejectCode.valueOf(codes[i]))));
        }
        String ended=codec.encode(Message.battleState(2,"",0,"DEFEAT",MonsterEntry.decode(MONSTER),List.of()));
        assertEquals("BATTLE_STATE round=2|turn=|timeLeftMs=0|result=DEFEAT|monster="+MONSTER+"|players=",ended);
    }
}
