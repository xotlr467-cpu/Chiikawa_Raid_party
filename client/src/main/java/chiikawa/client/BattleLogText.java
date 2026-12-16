package chiikawa.client;

import chiikawa.common.model.CardRef;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;

/**
 * 서버의 BATTLE_LOG를 콘솔과 창에서 함께 쓰는 한국어 한 줄로 바꾼다.
 * 효과의 순서와 실제 숫자를 보존하며, 효과가 없으면 화살표 접미부를 생략한다.
 * 게임 상태나 JavaFX에 의존하지 않는다.
 */
public final class BattleLogText {
    private BattleLogText() {}

    /** @param monsterName 아직 몬스터 상태가 없으면 null. 이때는 "몬스터"로 표시한다. */
    public static String format(Message message, String monsterName) {
        if (message.type() != MessageType.BATTLE_LOG) {
            throw new IllegalArgumentException("전투 기록 메시지가 아닙니다");
        }
        String actor = displayTarget(message.field(Message.ACTOR).orElseThrow(), monsterName);
        String action = actionName(message.field(Message.ACTION).orElseThrow());
        StringBuilder effects = new StringBuilder();
        BattleEntries.EffectEntry previous = null;
        for (var effect : BattleEntries.EffectEntry.decodeList(message.field(Message.EFFECTS).orElseThrow())) {
            if (previous != null && previous.target().equals(effect.target()) && previous.kind().equals(effect.kind())) {
                effects.append(", ").append(effect.amount());
            } else {
                if (!effects.isEmpty()) { effects.append(", "); }
                String kind = switch (effect.kind()) {
                    case "DAMAGE" -> "피해";
                    case "BLOCKED" -> "보호막 흡수";
                    case "SHIELD" -> "보호막";
                    case "HEAL" -> "회복";
                    case "BUFF" -> "강화";
                    case "DRAW" -> "카드 뽑기";
                    case "NEXT_ATTACK" -> "다음 공격 강화";
                    case "ENERGY_NEXT" -> "다음 턴 기력";
                    case "ENERGY" -> "기력";
                    case "LOSE_HP" -> "HP 감소";
                    default -> effect.kind();
                };
                effects.append(displayTarget(effect.target(), monsterName)).append(" ")
                        .append(kind).append(" ").append(effect.amount());
            }
            previous = effect;
        }
        return actor + ": " + action + (effects.isEmpty() ? "" : " → " + effects);
    }

    private static String actionName(String action) {
        try { return CardRef.parse(action).displayName(); }
        catch (IllegalArgumentException cardUnknown) {
            try { return MonsterAction.valueOf(action).displayName(); }
            catch (IllegalArgumentException monsterUnknown) {
                return switch (action) {
                    case Message.RESCUE -> "동료 부활";
                    case "DOWN" -> "쓰러짐";
                    case "LEFT" -> "연결 끊김(쓰러짐)";
                    case "TIMEOUT" -> "시간 초과";
                    default -> action;
                };
            }
        }
    }

    private static String displayTarget(String target, String monsterName) {
        return target.equals(BattleEntries.MONSTER_TARGET) ? monsterName == null ? "몬스터" : monsterName : target;
    }
}
