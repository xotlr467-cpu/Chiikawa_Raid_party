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
    RELIC("중간보스 전리품 · 팀 유물", TeamOffer.RELIC_SHIELD, TeamOffer.RELIC_REST),
    SPRING("맑은 샘", TeamOffer.SPRING_DRINK, TeamOffer.SPRING_BATHE),
    SHRINE("오래된 제단", TeamOffer.SHRINE_PRAY, TeamOffer.SHRINE_OFFER),
    ACORN_NEST("도토리 둥지", TeamOffer.NEST_GATHER, TeamOffer.NEST_RAID),
    SPORE_CAVE("보라 버섯 동굴", TeamOffer.CAVE_SNEAK, TeamOffer.CAVE_EXPLORE),
    CHIMERA_LAIR("키메라 굴", TeamOffer.LAIR_BAIT, TeamOffer.LAIR_FIGHT),
    TRAINING("숲속 수련장", TeamOffer.TRAINING_FOCUS, TeamOffer.TRAINING_SPAR),
    LIBRARY("숲속 서고", TeamOffer.LIBRARY_STUDY, TeamOffer.LIBRARY_COPY),
    MYSTERY_BOX("수상한 상자", TeamOffer.BOX_PRY, TeamOffer.BOX_OPEN),
    ELDER("숲의 장로", TeamOffer.ELDER_TEA, TeamOffer.ELDER_ADVICE);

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
            case SPRING -> SPRING;
            case SHRINE -> SHRINE;
            case ACORN_NEST -> ACORN_NEST;
            case SPORE_CAVE -> SPORE_CAVE;
            case CHIMERA_LAIR -> CHIMERA_LAIR;
            case TRAINING -> TRAINING;
            case LIBRARY -> LIBRARY;
            case MYSTERY_BOX -> MYSTERY_BOX;
            case ELDER -> ELDER;
            default -> throw new IllegalArgumentException("팀 투표가 없는 칸: " + node);
        };
    }
}
