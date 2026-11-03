package chiikawa.common.model;

import java.util.List;
import static chiikawa.common.model.EffectKind.*;
import static chiikawa.common.model.TargetKind.*;

/** 명세의 카드 기준값. 상태 계산과 효과 적용은 포함하지 않는다. */
public enum CardKind {
    KONG("콩",1,MONSTER,"피해 5",new CardEffect(DAMAGE,5,1,false)),
    GUARD("막기",1,ALLY,"보호막 6",new CardEffect(SHIELD,6,1,false)),
    CHEER("호호",1,ALLY,"회복 4",new CardEffect(HEAL,4,1,false)),
    GUARD_ALL("다 같이 막기",2,ALL_ALLIES,"아군 전원 보호막 5",new CardEffect(SHIELD,5,1,false)),
    HIT("치기",1,MONSTER,"피해 6",new CardEffect(DAMAGE,6,1,false)),
    CROUCH("웅크리기",1,SELF,"자신 보호막 5",new CardEffect(SHIELD,5,1,true)),
    BOOST("북돋기",1,ALLY,"강화 3",new CardEffect(BUFF,3,1,false)),
    HALF_HALF("반반",2,MONSTER,"피해 7, 자신 보호막 5",new CardEffect(DAMAGE,7,1,false),new CardEffect(SHIELD,5,1,true)),
    COMBO("연타",1,MONSTER,"피해 3 × 2번",new CardEffect(DAMAGE,3,2,false)),
    SCRATCH("할퀴기",1,MONSTER,"피해 6",new CardEffect(DAMAGE,6,1,false)),
    DODGE("피하기",1,SELF,"자신 보호막 4",new CardEffect(SHIELD,4,1,true)),
    FLURRY("난타",2,MONSTER,"피해 4 × 3번",new CardEffect(DAMAGE,4,3,false)),
    URA("우라!",0,SELF,"기력 +1, 자신 HP 2 잃음",new CardEffect(GAIN_ENERGY,1,1,true),new CardEffect(LOSE_HP,2,1,true));

    private final String displayName;
    private final int cost;
    private final TargetKind target;
    private final String description;
    private final List<CardEffect> effects;

    CardKind(String displayName,int cost,TargetKind target,String description,CardEffect... effects) {
        this.displayName=displayName; this.cost=cost; this.target=target;
        this.description=description; this.effects=List.of(effects);
    }
    public String displayName() { return displayName; }
    public int cost() { return cost; }
    public TargetKind target() { return target; }
    public String description() { return description; }
    public List<CardEffect> effects() { return effects; }
}
