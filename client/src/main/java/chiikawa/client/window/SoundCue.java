package chiikawa.client.window;

/**
 * 효과음 종류. 소리는 모두 {@link SoundSynth}가 코드로 만든다(외부 음원 없음).
 * 사건 무리마다 음색을 달리 해 귀로도 구분되게 한다: 버튼은 나무 실로폰, 카드는 종이 스침,
 * 맞음은 북소리, 회복·차례는 종소리, 결과는 짧은 가락.
 */
enum SoundCue {
    /** 버튼으로 요청을 보냄(준비·투표·선택·턴 종료 등). 가장 작고 짧다. */
    TAP(0.09, 0.26),
    /** 서버가 카드 사용을 알림(BATTLE_LOG). */
    CARD(0.16, 0.30),
    /** 몬스터가 피해를 입음. 또렷한 퐁 소리. */
    HIT(0.18, 0.40),
    /** 아군이 피해를 입음. 더 낮고 둔한 쿵 소리. */
    HURT(0.24, 0.38),
    /** 체력 회복. 올라가는 반짝임. */
    HEAL(0.38, 0.32),
    /** 보호막이 생김. 맑은 금속성 띵. */
    SHIELD(0.32, 0.30),
    /** 내 차례가 됨. 두 음 종소리. */
    TURN(0.42, 0.32),
    /** 거절·사용할 수 없음·연결 끊김. 낮은 두 번 뿅. */
    ERROR(0.22, 0.28),
    /** 방에 들어감(WELCOME)·다시 하기로 로비에 돌아옴. */
    JOIN(0.50, 0.34),
    /** 새 전투가 열림. 북 두 번과 짧은 신호. */
    BATTLE_START(0.45, 0.38),
    /** 전투 하나를 이김(최종 보스 제외). */
    BATTLE_WIN(0.70, 0.40),
    /** 판 전체를 이김. */
    RUN_VICTORY(1.30, 0.46),
    /** 판을 짐. 내려가는 가락. */
    RUN_DEFEAT(1.10, 0.40);

    private final double seconds;
    private final double level;

    SoundCue(double seconds, double level) {
        this.seconds = seconds;
        this.level = level;
    }

    /** 소리 길이(초). */
    double seconds() { return seconds; }

    /** 최고 크기(1이 최대). 모두 0.5 이하로 두어 여유를 남기고 기본을 은은하게 한다. */
    double level() { return level; }
}
