package chiikawa.common.model;

/** onSelf이면 카드 대상 대신 사용자를 대상으로 한다. */
public record CardEffect(EffectKind kind, int amount, int hits, boolean onSelf) {}
