package chiikawa.common.protocol;

import java.util.Optional;

/**
 * 027 상점 확장: CHOOSE의 option에 카드 후보 번호 대신 넣는 특수 키와 가격.
 * 카드 1장 구매·회복·카드 제거·유물 구매·{@link Message#SKIP}은 상점 한 번에 한 번만 하는 최종 행동이고,
 * 새로고침은 최종 행동 전에 한 번만 할 수 있다. 가격은 서버와 클라이언트가 함께 쓰며 최종 판단은 서버가 한다.
 */
public final class ShopActions {
    /** 내 HP를 최대 HP의 {@link #HEAL_PERCENT}%(내림, 최소 1) 회복. */
    public static final String HEAL = "SHOP_HEAL";
    /** 상품(카드 후보)을 다시 뽑는다. 구매 전 한 번. */
    public static final String REFRESH = "SHOP_REFRESH";
    /** 팀 유물 구매. 팀에 유물이 없을 때만 CHOICES의 relic 항목으로 나온다. */
    public static final String RELIC = "SHOP_RELIC";
    /** {@code SHOP_REMOVE_카드번호}: 내 덱에서 카드 한 장 제거. 제거 후에도 덱은 최소 장수 이상이어야 한다. */
    public static final String REMOVE_PREFIX = "SHOP_REMOVE_";

    public static final int HEAL_PRICE = 20;
    public static final int HEAL_PERCENT = 30;
    public static final int REMOVE_PRICE = 25;
    public static final int REFRESH_PRICE = 10;
    public static final int RELIC_PRICE = 30;
    /** 상점 제거 뒤 남아야 하는 덱 최소 장수. */
    public static final int MIN_DECK_SIZE = 5;

    private ShopActions() {
    }

    public static String remove(String cardId) {
        BattleEntries.validateField(cardId);
        return REMOVE_PREFIX + cardId;
    }

    /** 제거 키의 카드 번호. 제거 키가 아니면 빈 값. */
    public static Optional<String> removeTarget(String option) {
        if (option == null || !option.startsWith(REMOVE_PREFIX) || option.length() == REMOVE_PREFIX.length()) {
            return Optional.empty();
        }
        return Optional.of(option.substring(REMOVE_PREFIX.length()));
    }

    /** 카드 후보가 아닌 상점 특수 키인지. */
    public static boolean isAction(String option) {
        return HEAL.equals(option) || REFRESH.equals(option) || RELIC.equals(option) || removeTarget(option).isPresent();
    }
}
