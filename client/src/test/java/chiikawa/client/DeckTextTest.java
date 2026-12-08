package chiikawa.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeckTextTest {
    @Test
    void deckIsSeparateFromHandAndGroupsUpgradedCardsSeparately() {
        var ordinary = CardRef.of(CardKind.KONG);
        var upgraded = ordinary.upgrade();
        var cards = List.of(new HandCard("c1", ordinary), new HandCard("c2", ordinary), new HandCard("c3", upgraded));
        var view = new RunView();
        var codec = new MessageCodec();
        view.accept(codec.decode(codec.encode(Message.deck(cards))));
        view.accept(Message.hand(List.of(cards.getLast())));
        assertEquals(cards, view.deck());
        var rows = DeckText.rows(view.deck());
        assertEquals(2, rows.size());
        assertTrue(rows.getFirst().startsWith(ordinary.displayName() + " ×2"));
        assertTrue(rows.getLast().startsWith(upgraded.displayName() + " ×1"));
    }
}
