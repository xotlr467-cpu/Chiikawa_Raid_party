package chiikawa.server.battle;

/** 한 판의 모든 전투에서 공유하는 팀 구조 기회. 승리 뒤 일괄 회복과 별개다. */
public final class TeamRescue {
    private boolean used;

    boolean available() { return !used; }

    int use(BattlePlayer fallen) {
        if (used) throw new IllegalStateException("이미 사용한 구조 기회입니다");
        int hp = Math.ceilDiv(fallen.maxHp() * 30, 100);
        fallen.revive(hp);
        used = true;
        return hp;
    }
}
