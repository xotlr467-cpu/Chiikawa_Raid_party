package chiikawa.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.RunEntries.ChoiceKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** 018: 개인 DECK의 골드 잔액을 받은 값 그대로 보관한다. 항목이 없으면 기존 값을 유지한다. */
class DeckGoldViewTest {

    private static final List<HandCard> CARDS = List.of(new HandCard("c1", CardRef.of(CardKind.RAMPAGE)));
    private static final List<ChoiceOption> OPTIONS = List.of(new ChoiceOption("r1", CardRef.of(CardKind.RAMPAGE)));

    @Test
    void DECK의_골드로_잔액을_바꾼다() {
        RunView run = new RunView();
        run.accept(Message.deck(CARDS, 15));
        assertEquals(Optional.of(15), run.gold());
        assertEquals(CARDS, run.deck());
    }

    @Test
    void 구매_직후_대기_중에도_줄어든_잔액을_보인다() {
        RunView run = new RunView();
        run.accept(Message.runState(RunPhase.SHOP, 2, "2-1", List.of("1-1", "2-1"), List.of(), List.of(),
                List.of("가", "나"), 30000, 3));
        run.accept(Message.shopChoices(OPTIONS, List.of(15), 20));
        // 가가 산 뒤: 나를 기다리는 RUN_STATE와 개인 DECK이 온다.
        run.accept(Message.runState(RunPhase.SHOP, 2, "2-1", List.of("1-1", "2-1"), List.of(), List.of(),
                List.of("나"), 25000, 3));
        run.accept(Message.deck(CARDS, 5));

        assertEquals(Optional.of(5), run.gold());
        assertEquals(Optional.of(ChoiceKind.SHOP), run.choiceKind());
    }

    @Test
    void 골드가_없는_예전_DECK은_잔액을_그대로_둔다() {
        RunView run = new RunView();
        run.accept(Message.deck(List.of()));
        assertEquals(Optional.empty(), run.gold());
        run.accept(Message.deck(CARDS, 30));
        run.accept(Message.deck(CARDS));
        assertEquals(Optional.of(30), run.gold());
    }

    @Test
    void 음수_골드는_받지_않고_상태를_바꾸지_않는다() {
        RunView run = new RunView();
        run.accept(Message.deck(CARDS, 7));
        Message bad = Message.deck(List.of()).withField(Message.GOLD, "-1");
        assertThrows(IllegalArgumentException.class, () -> run.accept(bad));
        assertEquals(Optional.of(7), run.gold());
        assertEquals(CARDS, run.deck());
    }

    @Test
    void 코덱이_DECK의_골드를_허용한다() throws Exception {
        MessageCodec codec = new MessageCodec();
        Message decoded = codec.decode(codec.encode(Message.deck(CARDS, 12)));
        assertEquals("12", decoded.field(Message.GOLD).orElseThrow());
        assertEquals(Optional.empty(), codec.decode(codec.encode(Message.deck(CARDS))).field(Message.GOLD));
    }
}
