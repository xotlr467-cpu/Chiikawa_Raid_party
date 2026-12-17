package chiikawa.common.model;

import java.util.List;
import java.util.Objects;

/**
 * 카드 종류와 단계. 규약의 KONG, KONG+, KONG++는 각각 level 1, 2, 3이고
 * 화면에는 콩, 콩 +1, 콩 +2로 보인다.
 */
public record CardRef(CardKind kind, int level) {

    public static final String UPGRADE_MARK = "+";
    public static final int MAX_LEVEL = 3;

    public CardRef {
        Objects.requireNonNull(kind, "kind");
        if (level < 1 || level > MAX_LEVEL) {
            throw new IllegalArgumentException("카드 단계가 올바르지 않습니다: " + level);
        }
    }

    public CardRef(CardKind kind, boolean upgraded) {
        this(kind, upgraded ? 2 : 1);
    }

    public static CardRef of(CardKind kind) {
        return new CardRef(kind, 1);
    }

    /** 종류 키 뒤의 + 개수가 강화 횟수다. */
    public static CardRef parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("카드가 없습니다");
        }
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == '+') end--;
        String key = text.substring(0, end);
        int level = text.length() - end + 1;
        if (level > MAX_LEVEL || !key.matches("[A-Z_]+")) {
            throw new IllegalArgumentException("카드 형식이 올바르지 않습니다: " + text);
        }
        return new CardRef(CardKind.valueOf(key), level);
    }

    /** 규약에 쓰는 표기. */
    public String key() {
        return kind.name() + UPGRADE_MARK.repeat(level - 1);
    }

    /** 화면 이름. 기본은 이름 그대로, 강화하면 " +1", " +2"를 붙인다. 규약 키와는 따로다. */
    public String displayName() {
        return upgraded() ? kind.displayName() + " " + upgradeMark() : kind.displayName();
    }

    /** 강화 횟수 표기. 기본 카드는 빈 문자열, 강화하면 "+1", "+2". */
    public String upgradeMark() {
        return upgraded() ? UPGRADE_MARK + (level - 1) : "";
    }

    /** 단계 이름: 기본 / 강화 +1 / 최대 강화 +2. */
    public String levelLabel() {
        if (!upgraded()) return "기본";
        return (canUpgrade() ? "강화 " : "최대 강화 ") + upgradeMark();
    }

    public int cost() {
        return kind.cost();
    }

    public TargetKind target() {
        return kind.target();
    }

    /** 등급은 종류에 따른다. 강화해도 바뀌지 않는다. */
    public CardRarity rarity() {
        return kind.rarity();
    }

    public List<CardEffect> effects() {
        return kind.effectsAt(level);
    }

    public String description() {
        return kind.descriptionAt(level);
    }

    public boolean upgraded() { return level > 1; }
    public boolean canUpgrade() { return level < MAX_LEVEL; }

    public CardRef upgrade() {
        if (!canUpgrade()) {
            throw new IllegalStateException("최대 단계까지 강화된 카드입니다: " + key());
        }
        return new CardRef(kind, level + 1);
    }

    @Override
    public String toString() {
        return key();
    }
}
