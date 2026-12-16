package chiikawa.common.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.RunEntries.ChoiceKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.LogEvent;
import chiikawa.common.protocol.RunEntries.MapNode;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 014 상점 규약: SHOP 칸·단계, CHOICES의 가격과 잔액, 골드 기록, 거절 코드. */
class ShopMessageTest {

    private final MessageCodec codec = new MessageCodec();

    @Test
    void 상점_칸과_단계() {
        assertEquals("상점", NodeKind.SHOP.displayName());
        assertFalse(NodeKind.SHOP.isBattle());
        assertEquals("2-1:SHOP:-", new MapNode("2-1", NodeKind.SHOP, null).encode());
        assertEquals(NodeKind.SHOP, MapNode.decode("2-1:SHOP:-").kind());
        assertTrue(RunPhase.SHOP.isChoosing());
        assertFalse(RunPhase.SHOP.isVoting());
        assertFalse(RunPhase.SHOP.isOver());
        assertEquals("골드가 부족합니다", RejectCode.NOT_ENOUGH_GOLD.defaultMessage());
    }

    @Test
    void 상점_후보는_가격과_잔액을_함께_보낸다() {
        List<ChoiceOption> options = List.of(new ChoiceOption("r1", CardRef.of(CardKind.values()[0])),
                new ChoiceOption("r2", new CardRef(CardKind.values()[1], true)));
        Message message = Message.shopChoices(options, List.of(15, 35), 20);
        String line = codec.encode(message);
        assertEquals("CHOICES kind=SHOP|options=" + ChoiceOption.encodeList(options) + "|prices=15,35|gold=20", line);

        Message decoded = codec.decode(line);
        assertEquals(message, decoded);
        assertEquals(ChoiceKind.SHOP, ChoiceKind.valueOf(decoded.field(Message.KIND).orElseThrow()));
        assertEquals(List.of(15, 35), RunEntries.decodePrices(decoded.field(Message.PRICES).orElseThrow()));
        assertEquals("20", decoded.field(Message.GOLD).orElseThrow());
    }

    @Test
    void 잘못된_가격과_잔액은_만들지_않는다() {
        List<ChoiceOption> options = List.of(new ChoiceOption("r1", CardRef.of(CardKind.values()[0])));
        assertThrows(IllegalArgumentException.class, () -> Message.shopChoices(options, List.of(), 0));
        assertThrows(IllegalArgumentException.class, () -> Message.shopChoices(options, List.of(15), -1));
        assertThrows(IllegalArgumentException.class, () -> RunEntries.encodePrices(List.of(-1)));
        assertThrows(IllegalArgumentException.class, () -> RunEntries.decodePrices("10,-5"));
        assertThrows(IllegalArgumentException.class, () -> RunEntries.decodePrices("10,x"));
        assertEquals(List.of(), RunEntries.decodePrices(""));
    }

    @Test
    void 골드와_구매_기록() {
        assertEquals("RUN_LOG event=GOLD|target=가|value=15", codec.encode(Message.runLog(LogEvent.GOLD, "가", "15")));
        Message buy = codec.decode("RUN_LOG event=BUY|target=가|value=KONG:15");
        assertEquals(LogEvent.BUY, LogEvent.valueOf(buy.field(Message.EVENT).orElseThrow()));
        assertEquals("KONG:15", buy.field(Message.VALUE).orElseThrow());
    }
}
