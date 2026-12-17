package chiikawa.client.window;

import chiikawa.common.model.CardRarity;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;

/**
 * 강화·상점·제거 선택 카드의 등급별 이중 테두리 틀과 기력 배지, 강화 공방 배경 경로.
 * 모양과 색은 window/workshop.css 에서 정한다. 번들 글꼴에서 특수기호가 잘 안 보여 장식은 CSS 도형으로만 그린다.
 */
final class WorkshopCards {
    /** 강화 단계에서만 화면 전체에 cover로 까는 마법 공방 그림. */
    static final String BACKGROUND = "backgrounds/workshop.jpg";
    /** 강화 단계에서 ChoicePane에 붙는 화면 클래스. */
    static final String SCREEN = "workshop-screen";
    /** 모든 틀 카드에 붙는 공통 클래스. */
    static final String FRAME = "workshop-card";

    private WorkshopCards() {}

    /** 예: RARE → workshop-card-rare */
    static String frameClass(CardRarity rarity) {
        return FRAME + "-" + (rarity == null ? CardRarity.BASIC : rarity).name().toLowerCase(Locale.ROOT);
    }

    static List<String> frameClasses() {
        return Arrays.stream(CardRarity.values()).map(WorkshopCards::frameClass).toList();
    }

    /** 그림 오른쪽 위에 겹치는 둥근 기력 배지. 숫자만 보이고 낭독은 버튼 문장이 맡는다. */
    static Label energyBadge(int cost) {
        var badge = new Label(Integer.toString(cost));
        badge.getStyleClass().add("workshop-energy");
        badge.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        badge.setMouseTransparent(true);
        return badge;
    }
}
