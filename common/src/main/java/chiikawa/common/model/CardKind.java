package chiikawa.common.model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static chiikawa.common.model.EffectKind.*;
import static chiikawa.common.model.TargetKind.*;

/** 명세의 카드 기준값과 강화 규칙. 상태 계산과 효과 적용은 포함하지 않는다. */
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
    URA("우라!",0,SELF,"기력 +1, 자신 HP 2 잃음",new CardEffect(GAIN_ENERGY,1,1,true),new CardEffect(LOSE_HP,2,1,true)),
    // 004: 보상으로만 얻는 카드 (캐릭터마다 2종)
    TEARY_PUNCH("울먹 펀치",1,MONSTER,"피해 4, 자신 보호막 3",new CardEffect(DAMAGE,4,1,false),new CardEffect(SHIELD,3,1,true)),
    CHEER_SONG("응원가",2,ALL_ALLIES,"아군 전원 회복 3",new CardEffect(HEAL,3,1,false)),
    BIG_HIT("힘껏 치기",2,MONSTER,"피해 12",new CardEffect(DAMAGE,12,1,false)),
    RALLY("다 같이 힘내",2,ALL_ALLIES,"아군 전원 강화 2",new CardEffect(BUFF,2,1,false)),
    YAHA("야하!",0,MONSTER,"피해 3",new CardEffect(DAMAGE,3,1,false)),
    RAMPAGE("날뛰기",2,MONSTER,"피해 5 × 3번",new CardEffect(DAMAGE,5,3,false));


    private final String displayName;
    private final int cost;
    private final TargetKind target;
    private final String description;
    private final List<CardEffect> effects;
    private final List<CardEffect> upgradedEffects;
    private final String upgradedDescription;
    private final List<CardEffect> maxLevelEffects;
    private final String maxLevelDescription;

    CardKind(String displayName,int cost,TargetKind target,String description,CardEffect... effects) {
        this.displayName=displayName; this.cost=cost; this.target=target;
        this.description=description; this.effects=List.of(effects);
        this.upgradedEffects=this.effects.stream().map(CardKind::upgrade).toList();
        this.upgradedDescription=describeUpgrade(description,this.effects,upgradedEffects);
        this.maxLevelEffects = upgradedEffects.stream().map(CardKind::upgrade).toList();
        this.maxLevelDescription = describeUpgrade(description, this.effects, maxLevelEffects);
    }
    public String displayName() { return displayName; }
    public int cost() { return cost; }
    public TargetKind target() { return target; }
    public String description() { return description; }
    public List<CardEffect> effects() { return effects; }
    /** 강화된 카드의 효과. 비용과 대상은 그대로이다. */
    public List<CardEffect> upgradedEffects() { return upgradedEffects; }
    public String upgradedDescription() { return upgradedDescription; }

    List<CardEffect> effectsAt(int level) {
        return switch (level) {
            case 2 -> upgradedEffects;
            case 3 -> maxLevelEffects;
            default -> effects;
        };
    }

    String descriptionAt(int level) {
        return switch (level) {
            case 2 -> upgradedDescription;
            case 3 -> maxLevelDescription;
            default -> description;
        };
    }

    /** 캐릭터의 카드 묶음: 시작 덱의 카드 종류와 그 캐릭터의 보상 카드. 보상 후보는 여기서 고른다. */
    public static List<CardKind> pool(Character character) {
        return switch (character) {
            case CHIIKAWA -> List.of(KONG,GUARD,CHEER,GUARD_ALL,TEARY_PUNCH,CHEER_SONG);
            case HACHIWARE -> List.of(HIT,CROUCH,BOOST,HALF_HALF,BIG_HIT,RALLY);
            case USAGI -> List.of(COMBO,SCRATCH,DODGE,FLURRY,URA,YAHA,RAMPAGE);
        };
    }

    /**
     * 강화 규칙 (data-model 3번): 피해·보호막·회복 +3, 여러 번 때리는 피해는 한 번에 +1,
     * 강화(BUFF) +2, 기력 +1, HP 잃기는 그대로.
     */
    private static CardEffect upgrade(CardEffect effect) {
        int bonus = switch (effect.kind()) {
            case DAMAGE -> effect.hits() > 1 ? 1 : 3;
            case SHIELD, HEAL -> 3;
            case BUFF -> 2;
            case GAIN_ENERGY -> 1;
            case LOSE_HP -> 0;
        };
        return new CardEffect(effect.kind(), effect.amount() + bonus, effect.hits(), effect.onSelf());
    }

    /** 설명 글자의 숫자 중 효과 수치를 앞에서부터 차례로 찾아 강화 수치로 바꾼다. 횟수(× 2번)는 그대로 둔다. */
    private static String describeUpgrade(String description, List<CardEffect> base, List<CardEffect> upgraded) {
        // enum 상수를 만드는 중에는 static 필드를 쓸 수 없어 여기서 만든다.
        Matcher matcher = Pattern.compile("\\d+").matcher(description);
        List<int[]> replacements = new ArrayList<>();
        int effectIndex = 0;
        while (effectIndex < base.size() && matcher.find()) {
            if (Integer.parseInt(matcher.group()) == base.get(effectIndex).amount()) {
                replacements.add(new int[] {matcher.start(), matcher.end(), upgraded.get(effectIndex).amount()});
                effectIndex++;
            }
        }
        if (effectIndex != base.size()) {
            throw new IllegalStateException("설명에 효과 수치가 없습니다: " + description);
        }
        StringBuilder text = new StringBuilder(description);
        for (int i = replacements.size() - 1; i >= 0; i--) {
            int[] r = replacements.get(i);
            text.replace(r[0], r[1], String.valueOf(r[2]));
        }
        return text.toString();
    }
}
