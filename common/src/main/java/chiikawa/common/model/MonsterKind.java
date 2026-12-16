package chiikawa.common.model;

import java.util.List;

/**
 * 몬스터 종류 (data-model 4번). 이름은 메시지에 그대로 쓰므로 공백·콜론·쉼표를 넣지 않는다.
 * 그림 파일 이름은 종류 키와 같다(예: {@code images/monster/GOBLIN.png}).
 */
public enum MonsterKind {
    GOBLIN("고블린", Tier.NORMAL, List.of(20, 32, 56),
            MonsterAction.CLUB, MonsterAction.CLUB, MonsterAction.CACKLE),
    CHIMERA("키메라", Tier.NORMAL, List.of(24, 38, 66),
            MonsterAction.POUNCE, MonsterAction.HARDEN, MonsterAction.POUNCE),
    ACORN("도토링", Tier.NORMAL, List.of(22, 35, 61),
            MonsterAction.ROLL, MonsterAction.POUNCE, MonsterAction.ROLL),
    SPORE("보라송이", Tier.NORMAL, List.of(25, 40, 68),
            MonsterAction.SPORE_CLOUD, MonsterAction.POUNCE, MonsterAction.HARDEN),
    DEKATSUYO("데카츠요", Tier.MID_BOSS, List.of(40, 85, 200),
            MonsterAction.PUNCH, MonsterAction.SWING, MonsterAction.CHARGE),
    ANOKO("아노코", Tier.FINAL_BOSS, List.of(42, 145, 350),
            MonsterAction.ROAR, MonsterAction.SMASH, MonsterAction.QUAKE, MonsterAction.SMASH);

    /** 몬스터 단계. */
    public enum Tier { NORMAL, MID_BOSS, FINAL_BOSS }

    private final String displayName;
    private final Tier tier;
    private final List<Integer> maxHpByPlayers;
    private final List<MonsterAction> pattern;

    MonsterKind(String displayName, Tier tier, List<Integer> maxHpByPlayers, MonsterAction... pattern) {
        this.displayName = displayName;
        this.tier = tier;
        this.maxHpByPlayers = maxHpByPlayers;
        this.pattern = List.of(pattern);
    }

    public String displayName() { return displayName; }
    public Tier tier() { return tier; }

    /** 행동 순서. 끝까지 하면 처음부터 반복한다. */
    public List<MonsterAction> pattern() { return pattern; }

    /** @param playerCount 전투를 시작한 인원 (1~3) */
    public int maxHp(int playerCount) {
        if (playerCount < 1 || playerCount > maxHpByPlayers.size()) {
            throw new IllegalArgumentException("인원이 올바르지 않습니다: " + playerCount);
        }
        return maxHpByPlayers.get(playerCount - 1);
    }

    /** 강화를 빼고 한 번의 공격으로 한 사람이 받는 가장 큰 피해 (FR-013 비교용). */
    public int strongestHit() {
        return pattern.stream().mapToInt(MonsterAction::hit).max().orElse(0);
    }

    /** 일반 전투 칸에 나오는 몬스터. */
    public static List<MonsterKind> normals() {
        return List.of(GOBLIN, CHIMERA, ACORN, SPORE);
    }
}
