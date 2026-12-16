package chiikawa.client.window;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.EffectKind;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import java.util.List;
import java.util.Optional;

/**
 * 공격한 쪽이 상대 앞까지 다가갔다가 돌아오는 연출. 서버가 확정한 BATTLE_LOG만 읽고 규칙은 건드리지 않는다.
 * 대상이 여럿이면 한 번만 무리의 앞쪽까지 다가간다.
 */
record AttackApproach(String attacker, List<String> targets) {
    /**
     * 다가가기, 상대 앞에 서 있기, 돌아오기 시간(ms). 서 있는 시간은 공격 GIF가 끝날 때 제자리에 닿도록
     * (GIF 길이 - 돌아오기)로 정하되 이 범위로 자른다. 지금 GIF(740~900ms)로 한 번에 약 1초이며 다음 기록을 막지 않는다.
     */
    static final double OUT_MS = 160;
    static final double HOLD_MS = 260;
    static final double HOLD_MAX_MS = 700;
    static final double BACK_MS = 200;

    /** 공격 GIF 길이(없으면 0)에 맞춘 서 있는 시간. */
    static double hold(double attackClipMs) {
        return Math.max(HOLD_MS, Math.min(HOLD_MAX_MS, attackClipMs - BACK_MS));
    }
    /** 그림 둘레의 빈 곳을 감안해 상대 그림 안쪽으로 이만큼(더 작은 그림 너비 비율) 겹쳐 선다. */
    static final double OVERLAP = 0.25;

    static Optional<AttackApproach> from(Message message) {
        if (message.type() != MessageType.BATTLE_LOG) return Optional.empty();
        String actor = message.field(Message.ACTOR).orElse("");
        String action = message.field(Message.ACTION).orElse("");
        if (actor.equals(BattleEntries.MONSTER_TARGET)) {
            if (!monsterAttacks(action)) return Optional.empty();
            // 보호막에 모두 막혀도(BLOCKED) 맞은 사람 앞까지는 간다.
            var hit = BattleEntries.EffectEntry.decodeList(message.field(Message.EFFECTS).orElse("")).stream()
                    .filter(e -> e.kind().equals("DAMAGE") || e.kind().equals("BLOCKED"))
                    .map(BattleEntries.EffectEntry::target)
                    .filter(target -> !target.equals(actor)).distinct().toList();
            return hit.isEmpty() ? Optional.empty() : Optional.of(new AttackApproach(actor, hit));
        }
        try {
            boolean damages = CardRef.parse(action).effects().stream().anyMatch(e -> e.kind() == EffectKind.DAMAGE);
            // 플레이어의 상대는 언제나 몬스터 하나다. 피해가 0이거나 보호막에 막혀도 다가간다.
            return damages ? Optional.of(new AttackApproach(actor, List.of(BattleEntries.MONSTER_TARGET)))
                    : Optional.empty();
        } catch (IllegalArgumentException notCard) {
            return Optional.empty(); // TIMEOUT, DOWN, LEFT
        }
    }

    private static boolean monsterAttacks(String action) {
        try {
            var kind = MonsterAction.valueOf(action);
            return kind.damageOne() > 0 || kind.damageAll() > 0;
        } catch (IllegalArgumentException unknown) {
            return false;
        }
    }

    /**
     * 공격자를 가로로 옮길 거리. 상대(들)가 오른쪽에 있으면 그 왼쪽 끝에, 왼쪽에 있으면 오른쪽 끝에 선다.
     * 겹치는 폭은 공격자와 맨 앞 상대 그림 하나(frontWidth) 중 작은 쪽으로 정해, 무리 전체 너비에 따라 바뀌지 않는다.
     * 이미 맞닿아 있으면 움직이지 않으며, 뒤로 물러나지도 않는다.
     */
    static double travel(double attackerMinX, double attackerMaxX, double targetMinX, double targetMaxX, double frontWidth) {
        double attackerWidth = attackerMaxX - attackerMinX;
        double targetWidth = targetMaxX - targetMinX;
        if (attackerWidth <= 0 || targetWidth <= 0) return 0;
        double overlap = Math.min(attackerWidth, Math.min(targetWidth, frontWidth)) * OVERLAP;
        double attackerCenter = (attackerMinX + attackerMaxX) / 2;
        double targetCenter = (targetMinX + targetMaxX) / 2;
        if (targetCenter >= attackerCenter) return Math.max(0, targetMinX + overlap - attackerMaxX);
        return Math.min(0, targetMaxX - overlap - attackerMinX);
    }

    /**
     * 몬스터를 왼쪽으로 옮길 거리(0 이하). 몬스터 왼쪽 끝(left)이 파티 전체(생존·다운 모두)의 오른쪽 끝(rightmostAlly)에서
     * gap만큼 떨어진 곳까지만 다가가, 맞지 않은 캐릭터를 포함해 아무도 가리지 않는다.
     * 이미 그보다 가깝거나 값이 유효하지 않으면 움직이지 않으며, 오른쪽으로 물러나지도 않는다. 음수 gap은 0으로 본다.
     */
    static double monsterTravel(double left, double rightmostAlly, double gap) {
        if (!Double.isFinite(left) || !Double.isFinite(rightmostAlly) || Double.isNaN(gap)) return 0;
        double dx = rightmostAlly + Math.max(0, gap) - left;
        return dx < 0 ? dx : 0;
    }
}
