package chiikawa.common.model;

import java.util.Locale;

/**
 * 카드 등급. 시작 덱 카드는 기본, 캐릭터마다 보상 전용 2종은 희귀 하나와 전설 하나이다.
 * 가중치는 보상 후보를 뽑을 때 쓰며, 중간보스 보상은 높은 등급이 조금 더 자주 나온다.
 */
public enum CardRarity {
    BASIC("기본", 10, 6),
    RARE("희귀", 4, 5),
    LEGENDARY("전설", 2, 3);

    private final String displayName;
    private final int weight;
    private final int midBossWeight;

    CardRarity(String displayName, int weight, int midBossWeight) {
        this.displayName = displayName;
        this.weight = weight;
        this.midBossWeight = midBossWeight;
    }

    public String displayName() { return displayName; }

    /** 보상 후보로 뽑힐 상대 가중치. */
    public int weight(boolean midBoss) { return midBoss ? midBossWeight : weight; }

    /** 기본 등급은 화면에 따로 표시하지 않아도 된다. */
    public boolean special() { return this != BASIC; }

    /** 화면 스타일 클래스. 예: rarity-legendary */
    public String styleClass() { return "rarity-" + name().toLowerCase(Locale.ROOT); }
}
