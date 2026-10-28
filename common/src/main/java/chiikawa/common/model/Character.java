package chiikawa.common.model;

import java.util.Locale;
import java.util.Optional;

/** 플레이어가 고를 수 있는 캐릭터. 메시지에는 enum 이름(CHIIKAWA 등)으로 쓴다. */
public enum Character {
    CHIIKAWA("치이카와", "방어 · 회복"),
    HACHIWARE("하치와레", "균형 · 강화"),
    USAGI("우사기", "공격 · 연타");

    private final String displayName;
    private final String role;

    Character(String displayName, String role) {
        this.displayName = displayName;
        this.role = role;
    }

    public String displayName() {
        return displayName;
    }

    public String role() {
        return role;
    }

    /** 대소문자와 앞뒤 공백을 무시하고 이름으로 찾는다. 없으면 빈 값. */
    public static Optional<Character> fromName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        String key = name.trim().toUpperCase(Locale.ROOT);
        for (Character character : values()) {
            if (character.name().equals(key)) {
                return Optional.of(character);
            }
        }
        return Optional.empty();
    }
}
