package chiikawa.server.battle;

/** 플레이어와 몬스터가 함께 가진 전투 수치. 값의 범위만 지키고 규칙은 Battle이 처리한다. */
abstract class Combatant {

    private final int maxHp;
    private int hp;
    private int shield;
    private int buff;

    Combatant(int maxHp) {
        this.maxHp = maxHp;
        this.hp = maxHp;
    }

    /** BATTLE_LOG의 대상에 쓰는 이름. */
    abstract String logName();

    int maxHp() {
        return maxHp;
    }

    int hp() {
        return hp;
    }

    void setHp(int hp) {
        this.hp = Math.clamp(hp, 0, maxHp);
    }

    int shield() {
        return shield;
    }

    void setShield(int shield) {
        this.shield = Math.max(0, shield);
    }

    int buff() {
        return buff;
    }

    void setBuff(int buff) {
        this.buff = Math.max(0, buff);
    }
}
