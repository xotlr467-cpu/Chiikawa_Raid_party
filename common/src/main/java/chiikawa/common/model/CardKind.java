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
    CHEER("호호",1,ALLY,"회복 2",new CardEffect(HEAL,2,1,false)),
    GUARD_ALL("다 같이 막기",2,ALL_ALLIES,"아군 전원 보호막 5",new CardEffect(SHIELD,5,1,false)),
    HIT("치기",1,MONSTER,"피해 6",new CardEffect(DAMAGE,6,1,false)),
    CROUCH("웅크리기",1,SELF,"자신 보호막 5",new CardEffect(SHIELD,5,1,true)),
    BOOST("북돋기",1,ALLY,"강화 3",new CardEffect(BUFF,3,1,false)),
    HALF_HALF("반반",2,MONSTER,"피해 7, 자신 보호막 6",new CardEffect(DAMAGE,7,1,false),new CardEffect(SHIELD,6,1,true)),
    COMBO("연타",1,MONSTER,"피해 3 × 2번",new CardEffect(DAMAGE,3,2,false)),
    SCRATCH("할퀴기",1,MONSTER,"피해 6",new CardEffect(DAMAGE,6,1,false)),
    DODGE("피하기",1,SELF,"자신 보호막 6",new CardEffect(SHIELD,6,1,true)),
    FLURRY("난타",2,MONSTER,"피해 4 × 3번",new CardEffect(DAMAGE,4,3,false)),
    URA("우라!",0,SELF,"기력 +1, 자신 HP 1 잃음",new CardEffect(GAIN_ENERGY,1,1,true),new CardEffect(LOSE_HP,1,1,true)),
    // 004: 보상으로만 얻는 카드 (캐릭터마다 2종). 희귀는 작은 부가 효과, 전설은 기력 1을 돌려받는다.
    // 특수 효과는 강화(v2, v3)해도 수치가 그대로이다.
    TEARY_PUNCH("울먹 펀치",1,MONSTER,"피해 4, 자신 보호막 3",CardRarity.RARE,
            new Special("자신 회복 2",new CardEffect(HEAL,2,1,true)),
            new CardEffect(DAMAGE,4,1,false),new CardEffect(SHIELD,3,1,true)),
    CHEER_SONG("응원가",2,ALL_ALLIES,"아군 전원 회복 3",CardRarity.LEGENDARY,
            new Special("기력 +1",new CardEffect(GAIN_ENERGY,1,1,true)),
            new CardEffect(HEAL,3,1,false)),
    BIG_HIT("힘껏 치기",2,MONSTER,"피해 12",CardRarity.RARE,
            new Special("자신 보호막 3",new CardEffect(SHIELD,3,1,true)),
            new CardEffect(DAMAGE,12,1,false)),
    RALLY("다 같이 힘내",2,ALL_ALLIES,"아군 전원 강화 2",CardRarity.LEGENDARY,
            new Special("기력 +1",new CardEffect(GAIN_ENERGY,1,1,true)),
            new CardEffect(BUFF,2,1,false)),
    YAHA("야하!",0,MONSTER,"피해 3",CardRarity.RARE,
            new Special("자신 보호막 2",new CardEffect(SHIELD,2,1,true)),
            new CardEffect(DAMAGE,3,1,false)),
    RAMPAGE("날뛰기",2,MONSTER,"피해 5 × 3번",CardRarity.LEGENDARY,
            new Special("기력 +1",new CardEffect(GAIN_ENERGY,1,1,true)),
            new CardEffect(DAMAGE,5,3,false)),
    // 017: 보상 후보에만 더하는 카드 15종 (캐릭터마다 기본 2, 희귀 2, 전설 1). 특수 효과 없이 모든 효과가 강화된다.
    RICE_BALL("주먹밥",1,ALLY,"회복 5",new CardEffect(HEAL,5,1,false)),
    COURAGE("용기 내기",1,SELF,"자신 보호막 5, 카드 1장 뽑기",
            new CardEffect(SHIELD,5,1,true),new CardEffect(DRAW,1,1,true)),
    TEARS("눈물의 응원",2,ALL_ALLIES,"아군 전원 회복 4",CardRarity.RARE,new CardEffect(HEAL,4,1,false)),
    PROTECT("친구 지키기",2,ALLY,"보호막 12",CardRarity.RARE,new CardEffect(SHIELD,12,1,false)),
    HEART("모두의 마음",3,ALL_ALLIES,"아군 전원 회복 6, 보호막 8",CardRarity.LEGENDARY,
            new CardEffect(HEAL,6,1,false),new CardEffect(SHIELD,8,1,false)),
    PLAN("작전 회의",1,SELF,"카드 2장 뽑기",new CardEffect(DRAW,2,1,true)),
    STRIKE("힘찬 일격",1,MONSTER,"피해 7",new CardEffect(DAMAGE,7,1,false)),
    SONG("신나는 노래",2,ALL_ALLIES,"아군 전원 강화 4",CardRarity.RARE,new CardEffect(BUFF,4,1,false)),
    FOCUS("집중 공격",2,MONSTER,"피해 10, 자신 다음 공격 +3",CardRarity.RARE,
            new CardEffect(DAMAGE,10,1,false),new CardEffect(NEXT_ATTACK,3,1,true)),
    FRIENDSHIP("우정의 힘",3,ALL_ALLIES,"아군 전원 다음 턴 기력 +1, 다음 공격 +5",CardRarity.LEGENDARY,
            new CardEffect(NEXT_TURN_ENERGY,1,1,false),new CardEffect(NEXT_ATTACK,5,1,false)),
    CARROT("당근 먹기",0,SELF,"자신 회복 2, 카드 1장 뽑기, 소멸",
            new CardEffect(HEAL,2,1,true),new CardEffect(DRAW,1,1,true)),
    URYAYA("우랴랴!",1,MONSTER,"피해 2 × 3번",new CardEffect(DAMAGE,2,3,false)),
    SPIN("빙글빙글",2,MONSTER,"피해 3 × 5번",CardRarity.RARE,new CardEffect(DAMAGE,3,5,false)),
    FRENZY("폭주",1,MONSTER,"자신 HP 4 잃음, 피해 13",CardRarity.RARE,
            new CardEffect(LOSE_HP,4,1,true),new CardEffect(DAMAGE,13,1,false)),
    FINISH("초필살 야하!",3,MONSTER,"피해 5 × 6번",CardRarity.LEGENDARY,new CardEffect(DAMAGE,5,6,false));

    /** 희귀·전설 카드의 특수 효과. 설명 글자는 기본 설명 뒤에 붙고, 강화 규칙을 적용하지 않는다. */
    private record Special(String text, CardEffect... effects) {
    }

    private final String displayName;
    private final int cost;
    private final TargetKind target;
    private final CardRarity rarity;
    private final String description;
    private final List<CardEffect> effects;
    private final List<CardEffect> upgradedEffects;
    private final String upgradedDescription;
    private final List<CardEffect> maxLevelEffects;
    private final String maxLevelDescription;
    private final List<CardEffect> specialEffects;
    private final String specialDescription;

    CardKind(String displayName,int cost,TargetKind target,String description,CardEffect... effects) {
        this(displayName, cost, target, description, CardRarity.BASIC, null, effects);
    }

    /** 017: 등급만 있고 특수 효과가 없는 카드. */
    CardKind(String displayName,int cost,TargetKind target,String description,CardRarity rarity,CardEffect... effects) {
        this(displayName, cost, target, description, rarity, null, effects);
    }

    CardKind(String displayName,int cost,TargetKind target,String description,CardRarity rarity,
             Special special,CardEffect... effects) {
        this.displayName=displayName; this.cost=cost; this.target=target; this.rarity=rarity;
        List<CardEffect> base = List.of(effects);
        this.specialEffects = special == null ? List.of() : List.of(special.effects());
        this.specialDescription = special == null ? "" : special.text();
        List<CardEffect> upgraded = base.stream().map(CardKind::upgrade).toList();
        List<CardEffect> maxLevel = upgraded.stream().map(CardKind::upgrade).toList();
        this.description = withSpecial(description, specialDescription);
        this.effects = withSpecial(base, specialEffects);
        this.upgradedEffects = withSpecial(upgraded, specialEffects);
        this.upgradedDescription = withSpecial(describeUpgrade(description, base, upgraded), specialDescription);
        this.maxLevelEffects = withSpecial(maxLevel, specialEffects);
        this.maxLevelDescription = withSpecial(describeUpgrade(description, base, maxLevel), specialDescription);
    }

    private static String withSpecial(String description, String special) {
        return special.isEmpty() ? description : description + ", " + special;
    }

    private static List<CardEffect> withSpecial(List<CardEffect> effects, List<CardEffect> special) {
        List<CardEffect> all = new ArrayList<>(effects);
        all.addAll(special);
        return List.copyOf(all);
    }

    public String displayName() { return displayName; }
    public int cost() { return cost; }
    public TargetKind target() { return target; }
    public CardRarity rarity() { return rarity; }
    /** 특수 효과가 있으면 그 설명까지 포함한다. */
    public String description() { return description; }
    public List<CardEffect> effects() { return effects; }
    /** 희귀·전설 카드의 특수 효과. 단계와 관계없이 같다. 기본 카드는 빈 목록. */
    public List<CardEffect> specialEffects() { return specialEffects; }
    /** 특수 효과 설명. 기본 카드는 빈 글자. */
    public String specialDescription() { return specialDescription; }
    /** 강화된 카드의 효과. 비용과 대상은 그대로이다. */
    public List<CardEffect> upgradedEffects() { return upgradedEffects; }
    public String upgradedDescription() { return upgradedDescription; }

    /** 쓰면 버린 더미로 가지 않고 이번 전투에서 사라지는 카드 (무한 뽑기 방지). 다음 전투에는 덱에 그대로 있다. */
    public boolean exhausts() { return this == CARROT; }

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
            case CHIIKAWA -> List.of(KONG,GUARD,CHEER,GUARD_ALL,TEARY_PUNCH,CHEER_SONG,
                    RICE_BALL,COURAGE,TEARS,PROTECT,HEART);
            case HACHIWARE -> List.of(HIT,CROUCH,BOOST,HALF_HALF,BIG_HIT,RALLY,
                    PLAN,STRIKE,SONG,FOCUS,FRIENDSHIP);
            case USAGI -> List.of(COMBO,SCRATCH,DODGE,FLURRY,URA,YAHA,RAMPAGE,
                    CARROT,URYAYA,SPIN,FRENZY,FINISH);
        };
    }

    /**
     * 강화 규칙 (data-model 3번): 피해·보호막·회복 +3, 여러 번 때리는 피해는 한 번에 +1,
     * 강화(BUFF) +2, 기력 +1, HP 잃기는 그대로.
     * 017: 다음 공격 +2, 카드 뽑기와 다음 턴 기력은 그대로 (무한 뽑기·기력 폭주 방지).
     */
    private static CardEffect upgrade(CardEffect effect) {
        int bonus = switch (effect.kind()) {
            case DAMAGE -> effect.hits() > 1 ? 1 : 3;
            case SHIELD, HEAL -> 3;
            case BUFF -> 2;
            case GAIN_ENERGY -> 1;
            case LOSE_HP, DRAW, NEXT_TURN_ENERGY -> 0;
            case NEXT_ATTACK -> 2;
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
