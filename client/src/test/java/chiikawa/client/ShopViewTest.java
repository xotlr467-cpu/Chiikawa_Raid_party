package chiikawa.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RunEntries.ChoiceKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.LogEvent;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** 014: 상점 후보의 가격·잔액을 받은 값 그대로 보관하고, 골드·구매 기록을 한국어로 보여 준다. */
class ShopViewTest {

    private static final List<ChoiceOption> OPTIONS = List.of(
            new ChoiceOption("r1", CardRef.of(CardKind.RAMPAGE)),
            new ChoiceOption("r2", new CardRef(CardKind.RAMPAGE, true)));

    private static Message shopState() {
        return Message.runState(RunPhase.SHOP, 2, "2-1", List.of("1-1", "2-1"), List.of(), List.of(),
                List.of("가"), 30000, 3);
    }

    @Test
    void 상점_후보의_가격과_잔액을_보관한다() {
        RunView run = new RunView();
        run.accept(shopState());
        run.accept(Message.shopChoices(OPTIONS, List.of(15, 25), 20));

        assertEquals(Optional.of(ChoiceKind.SHOP), run.choiceKind());
        assertEquals(OPTIONS, run.choices());
        assertEquals(Optional.of(15), run.priceOf("r1"));
        assertEquals(Optional.of(25), run.priceOf("r2"));
        assertEquals(Optional.empty(), run.priceOf("r3"));
        assertEquals(Optional.of(20), run.gold());
    }

    @Test
    void 다른_단계로_가면_가격은_지우고_잔액은_남긴다() {
        RunView run = new RunView();
        run.accept(shopState());
        run.accept(Message.shopChoices(OPTIONS, List.of(15, 25), 20));
        run.accept(Message.runState(RunPhase.BATTLE, 3, "3-1", List.of("1-1", "2-1", "3-1"), List.of(), List.of(),
                List.of(), 0, 3));

        assertEquals(Optional.empty(), run.priceOf("r1"));
        assertTrue(run.choices().isEmpty());
        assertEquals(Optional.of(20), run.gold());
    }

    @Test
    void 보상_후보에는_가격이_없다() {
        RunView run = new RunView();
        run.accept(Message.choices(ChoiceKind.REWARD, OPTIONS));
        assertEquals(Optional.empty(), run.priceOf("r1"));
        assertEquals(Optional.empty(), run.gold());
    }

    @Test
    void 가격이_빠지거나_수가_다른_상점_후보는_받지_않는다() {
        RunView run = new RunView();
        Message missing = new Message(chiikawa.common.protocol.MessageType.CHOICES, Map.of(
                Message.KIND, "SHOP", Message.OPTIONS, ChoiceOption.encodeList(OPTIONS), Message.GOLD, "5"));
        assertThrows(IllegalArgumentException.class, () -> run.accept(missing));
        Message mismatch = Message.shopChoices(OPTIONS, List.of(15, 25), 5).withField(Message.PRICES, "15");
        assertThrows(IllegalArgumentException.class, () -> run.accept(mismatch));
        assertTrue(run.choiceKind().isEmpty(), "잘못된 메시지는 상태를 바꾸지 않는다");
    }

    @Test
    void 골드와_구매_기록_문구() {
        assertEquals("가 15골드 받음", RunLogText.format(Message.runLog(LogEvent.GOLD, "가", "15")));
        assertEquals("가 상점에서 카드 구매: 날뛰기 (15골드)",
                RunLogText.format(Message.runLog(LogEvent.BUY, "가", "RAMPAGE:15")));
    }
}
