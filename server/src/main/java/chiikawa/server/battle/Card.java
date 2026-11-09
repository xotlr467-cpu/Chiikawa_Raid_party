package chiikawa.server.battle;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;

/** 카드 한 장. id는 판 안에서 겹치지 않는 c1, c2 … 형식이고 판이 끝날 때까지 바뀌지 않는다. */
public record Card(String id, CardRef card) {

    public Card(String id, CardKind kind) {
        this(id, CardRef.of(kind));
    }

    public CardKind kind() {
        return card.kind();
    }
}
