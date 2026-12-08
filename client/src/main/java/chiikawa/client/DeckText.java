package chiikawa.client;

import chiikawa.common.model.CardRef;
import chiikawa.common.protocol.BattleEntries.HandCard;
import java.util.LinkedHashMap;
import java.util.List;

/** 카드 종류별로 묶되, 강화한 카드는 따로 센다. */
public final class DeckText {
    private DeckText() {}

    public static List<String> rows(List<HandCard> deck) {
        var counts = new LinkedHashMap<CardRef, Integer>();
        for (HandCard card : deck) counts.merge(card.card(), 1, Integer::sum);
        return counts.entrySet().stream().map(entry -> {
            CardRef card = entry.getKey();
            return card.displayName() + " ×" + entry.getValue() + "  ·  기력 " + card.cost()
                    + "  ·  " + card.description();
        }).toList();
    }
}
