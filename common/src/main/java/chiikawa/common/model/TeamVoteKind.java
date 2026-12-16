package chiikawa.common.model;

import java.util.List;

/**
 * 두 선택지의 첫 항목은 무투표 또는 방장 표가 없는 동점에서 적용한다.
 * RELIC의 두 항목은 예전 기본값일 뿐이고, 실제 후보는 서버가 {@link TeamOffer#relics()}에서 무작위로 두 개 골라 OPTIONS로 보낸다.
 */
public enum TeamVoteKind {
    MERCHANT("숲속 상인", TeamOffer.HERBS, TeamOffer.UPGRADE),
    CAMP("숲속 쉼터", TeamOffer.CAMP_SKIP, TeamOffer.REMOVE),
    AMBUSH("갈림길 매복", TeamOffer.AMBUSH_SKIP, TeamOffer.AMBUSH_FIGHT),
    RELIC("중간보스 전리품 · 팀 유물", TeamOffer.RELIC_SHIELD, TeamOffer.RELIC_REST);

    private final String title;
    private final List<TeamOffer> offers;

    TeamVoteKind(String title, TeamOffer first, TeamOffer second) {
        this.title = title;
        offers = List.of(first, second);
    }

    public String title() { return title; }
    public List<TeamOffer> offers() { return offers; }

    public static TeamVoteKind at(NodeKind node) {
        return switch (node) {
            case EVENT -> MERCHANT;
            case DECK_CAMP -> CAMP;
            case AMBUSH -> AMBUSH;
            case MID_BOSS -> RELIC;
            default -> throw new IllegalArgumentException("팀 투표가 없는 칸: " + node);
        };
    }
}
