package chiikawa.common.model;

import java.util.Optional;

/**
 * 019 난이도. 방장이 로비에서 고르고, 적 최대 HP에만 배율을 건다 (모든 전투).
 * 보통(NORMAL)은 기존 수치 그대로이다.
 */
public enum Difficulty {
    EASY("쉬움", 80),
    NORMAL("보통", 100),
    HARD("어려움", 125),
    EXTREME("극한", 150);

    /** 아무도 고르지 않았을 때, 그리고 ROOM_STATE에 난이도 항목이 없을 때의 값. */
    public static final Difficulty DEFAULT = NORMAL;

    private final String displayName;
    private final int hpPercent;

    Difficulty(String displayName, int hpPercent) {
        this.displayName = displayName;
        this.hpPercent = hpPercent;
    }

    public String displayName() {
        return displayName;
    }

    /** 적 최대 HP 배율 (%). */
    public int hpPercent() {
        return hpPercent;
    }

    /** 기본 최대 HP에 배율을 건다. 반올림하고 최소 1이다. */
    public int scaleHp(int baseHp) {
        return Math.max(1, (int) Math.round(baseHp * hpPercent / 100.0));
    }

    /** 이름(EASY 등)으로 찾는다. 대소문자는 가리지 않는다. 없거나 null이면 빈 값. */
    public static Optional<Difficulty> fromName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        for (Difficulty difficulty : values()) {
            if (difficulty.name().equalsIgnoreCase(name.trim())) {
                return Optional.of(difficulty);
            }
        }
        return Optional.empty();
    }
}
