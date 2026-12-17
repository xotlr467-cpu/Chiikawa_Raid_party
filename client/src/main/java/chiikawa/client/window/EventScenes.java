package chiikawa.client.window;

import chiikawa.common.model.TeamVoteKind;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 팀 이벤트 13종의 장면 그림 경로, 색 테마 클래스, 짧은 장면 묘사.
 * 그림은 16:9 풀블리드 장면이고 핵심 물체는 화면 가로 50%, 세로 42% 부근에 놓인다.
 * 그림이 아직 없으면 테마 색 바탕만 보인다.
 */
final class EventScenes {
    static final String DIRECTORY = "backgrounds/events/";

    private EventScenes() {}

    /** 예: SPORE_CAVE → backgrounds/events/spore_cave.jpg */
    static String backgroundPath(TeamVoteKind kind) {
        return DIRECTORY + key(kind) + ".jpg";
    }

    /** 화면 루트에 붙는 색 테마 클래스. 예: SPORE_CAVE → event-spore_cave */
    static String themeClass(TeamVoteKind kind) {
        return "event-" + key(kind);
    }

    static List<String> themeClasses() {
        return Arrays.stream(TeamVoteKind.values()).map(EventScenes::themeClass).toList();
    }

    static String title(TeamVoteKind kind) {
        return kind == TeamVoteKind.RELIC ? "팀 유물 선택" : kind.title();
    }

    static String description(TeamVoteKind kind) {
        return switch (kind) {
            case MERCHANT -> "덤불 옆 수레에서 상인이 손짓합니다.";
            case CAMP -> "모닥불이 타닥타닥, 잠시 쉬어 갈 곳입니다.";
            case AMBUSH -> "숲길 덤불 뒤에 고블린이 숨어 있습니다!";
            case RELIC -> "중간 보스를 쓰러뜨리고 전리품을 찾았습니다.";
            case SPRING -> "반짝이는 샘물이 조용히 솟아납니다.";
            case SHRINE -> "이끼 낀 제단에 희미한 빛이 감돕니다.";
            case ACORN_NEST -> "나무 위 둥지에 도토리가 가득합니다.";
            case SPORE_CAVE -> "보랏빛 포자가 동굴 속을 떠다닙니다.";
            case CHIMERA_LAIR -> "굴 깊은 곳에서 낮은 숨소리가 들립니다.";
            case TRAINING -> "허수아비와 목검이 기다리는 수련장입니다.";
            case LIBRARY -> "먼지 쌓인 책장 사이로 햇빛이 듭니다.";
            case MYSTERY_BOX -> "덜컹거리는 상자 하나가 길을 막고 있습니다.";
            case ELDER -> "큰 나무 아래 장로가 찻잔을 건넵니다.";
        };
    }

    private static String key(TeamVoteKind kind) {
        return kind.name().toLowerCase(Locale.ROOT);
    }
}
