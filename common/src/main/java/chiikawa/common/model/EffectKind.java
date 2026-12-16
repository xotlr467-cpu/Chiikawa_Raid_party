package chiikawa.common.model;

/**
 * 카드에 적힌 효과. 전투 기록의 BLOCKED/ENERGY 표기와 구분한다.
 * DRAW: 사용자가 카드를 뽑는다. NEXT_ATTACK: 받는 사람의 다음 공격 카드 피해 +양 (한 번 쓰면 사라짐).
 * NEXT_TURN_ENERGY: 받는 사람이 다음 차례 시작에 기력 +양.
 */
public enum EffectKind { DAMAGE, SHIELD, HEAL, BUFF, GAIN_ENERGY, LOSE_HP, DRAW, NEXT_ATTACK, NEXT_TURN_ENERGY }
