package chiikawa.common.model;

import java.util.List;
import java.util.Objects;

/**
 * 카드 한 장의 종류와 강화 여부. 규약에서는 종류 키 뒤에 {@code +}를 붙여 강화를 나타낸다(예: {@code KONG+}).
 * 강화된 카드는 다시 강화할 수 없다.
 */
public record CardRef(CardKind kind, boolean upgraded) {

    public static final String UPGRADE_MARK = "+";

    public CardRef {
        Objects.requireNonNull(kind, "kind");
    }

    public static CardRef of(CardKind kind) {
        return new CardRef(kind, false);
    }

    /** {@code KONG} 또는 {@code KONG+}를 읽는다. 다른 형식이면 IllegalArgumentException. */
    public static CardRef parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("카드가 없습니다");
        }
        boolean upgraded = text.endsWith(UPGRADE_MARK);
        String key = upgraded ? text.substring(0, text.length() - UPGRADE_MARK.length()) : text;
        if (!key.matches("[A-Z_]+")) {
            throw new IllegalArgumentException("카드 형식이 올바르지 않습니다: " + text);
        }
        return new CardRef(CardKind.valueOf(key), upgraded);
    }

    /** 규약에 쓰는 표기. */
    public String key() {
        return kind.name() + (upgraded ? UPGRADE_MARK : "");
    }

    /** 화면 이름. 강화되었으면 "콩+"처럼 붙인다. */
    public String displayName() {
        return kind.displayName() + (upgraded ? UPGRADE_MARK : "");
    }

    public int cost() {
        return kind.cost();
    }

    public TargetKind target() {
        return kind.target();
    }

    public List<CardEffect> effects() {
        return upgraded ? kind.upgradedEffects() : kind.effects();
    }

    public String description() {
        return upgraded ? kind.upgradedDescription() : kind.description();
    }

    public CardRef upgrade() {
        if (upgraded) {
            throw new IllegalStateException("이미 강화된 카드입니다: " + key());
        }
        return new CardRef(kind, true);
    }

    @Override
    public String toString() {
        return key();
    }
}
