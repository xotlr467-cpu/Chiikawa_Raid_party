package chiikawa.server.battle;

import chiikawa.common.model.EffectKind;

/** 다른 패키지(run)의 시험에서 전투 상황을 만들 때 쓰는 도우미. 시험 코드에만 있다. */
public final class BattleTestAccess {

    private BattleTestAccess() {
    }

    public static void setMonsterHp(Battle battle, int hp) {
        battle.monster().setHp(hp);
        battle.monster().setShield(0);
    }

    public static void setPlayerHp(Battle battle, String nickname, int hp) {
        battle.player(nickname).setHp(hp);
    }

    /** 손패에서 지금 기력으로 쓸 수 있는 공격 카드 번호. */
    public static String attackCard(Battle battle, String nickname) {
        BattlePlayer player = battle.player(nickname);
        return player.pile().hand().stream()
                .filter(card -> card.card().cost() <= player.energy()
                        && card.card().effects().stream().anyMatch(effect -> effect.kind() == EffectKind.DAMAGE))
                .findFirst().orElseThrow().id();
    }
}
