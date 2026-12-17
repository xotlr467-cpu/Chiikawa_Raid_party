package chiikawa.client.window;

import chiikawa.client.CardLabels;
import chiikawa.common.model.CardRef;
import java.util.Optional;

/** 선택 화면·손패에 쓰는 카드 문구. 내부 id와 규약 키는 보이지 않는다. */
final class ChoiceText {
    private ChoiceText() {}

    /** 번들 글꼴에서 곱셈 기호가 공백으로 보여 화면에는 x를 쓴다. */
    static String plain(String text) {
        return text.replace('×', 'x');
    }

    /** 카드 이름 줄: "7번 · 콩 +1". */
    static String title(String id, CardRef card) {
        return CardLabels.number(id) + " · " + card.displayName();
    }

    /** 이름 아래 줄: "기력 1 · 15골드". */
    static String meta(CardRef card, Optional<Integer> price) {
        return "기력 " + card.cost() + price.map(value -> " · " + value + "골드").orElse("");
    }

    /** 강화 비교 두 줄. 최대 단계라면 지금 줄만 보인다. */
    static String upgrade(CardRef card) {
        String now = "지금 " + card.levelLabel() + ": " + plain(card.description());
        if (!card.canUpgrade()) return now;
        CardRef next = card.upgrade();
        return now + "\n다음 " + next.levelLabel() + ": " + plain(next.description());
    }

    /** 선택지 카드 본문. 강화 선택이면 두 줄 비교, 아니면 효과 한 줄. */
    static String body(CardRef card, boolean upgrade) {
        return upgrade ? upgrade(card) : plain(card.description());
    }

    /** 손패 이름과 따로 두는 강화 배지: 기본은 없음, "+1", "+2(최대)". */
    static Optional<String> badge(CardRef card) {
        if (!card.upgraded()) return Optional.empty();
        return Optional.of(card.upgradeMark() + (card.canUpgrade() ? "" : "(최대)"));
    }

    /** 손패 카드 이름과 단계: "콩", "콩 강화 +1", "콩 최대 강화 +2". */
    static String nameWithLevel(CardRef card) {
        return card.kind().displayName() + (card.upgraded() ? " " + card.levelLabel() : "");
    }

    /** 손패 카드의 화면 낭독 문구. 내부 id 대신 "7번"처럼 읽는다. */
    static String handAccessible(CardChoice choice) {
        return CardLabels.number(choice.id()) + " " + nameWithLevel(choice.card())
                + choice.rarityBadge().map(text -> " " + text).orElse("")
                + " 기력 " + choice.cost() + " " + plain(choice.description())
                + choice.damageDetail().map(detail -> " " + detail).orElse("");
    }

    /** 손패 카드 툴팁. 예상 피해가 있으면 다음 줄에 덧붙인다. */
    static String handTooltip(CardChoice choice) {
        return nameWithLevel(choice.card()) + " · 기력 " + choice.cost() + " · " + plain(choice.description())
                + choice.damageDetail().map(detail -> "\n" + detail).orElse("");
    }

    /** 상점 카드 제거 메뉴 한 줄. */
    static String removeItem(String id, CardRef card) {
        return title(id, card) + " · " + plain(card.description());
    }
}
