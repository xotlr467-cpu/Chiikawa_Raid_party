package chiikawa.server.battle;

import chiikawa.common.model.CardKind;

/** 전투 안의 카드 한 장. id는 전투 안에서 겹치지 않는 c1, c2 … 형식이다. */
record Card(String id, CardKind kind) {
}
