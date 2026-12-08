package chiikawa.common.protocol;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 전투 규약의 콜론/쉼표 목록 변환. 게임 규칙의 검증은 서버가 맡는다. */
public final class BattleEntries {
    public static final String MONSTER_TARGET="@MONSTER";
    private BattleEntries() {}

    public record MonsterEntry(String name,int hp,int maxHp,int shield,int buff,MonsterAction intent) {
        public String encode() { return join(name,hp,maxHp,shield,buff,intent); }
        public static MonsterEntry decode(String text) {
            String[] f=fields(text,6);
            return new MonsterEntry(f[0],number(f[1]),number(f[2]),number(f[3]),number(f[4]),MonsterAction.valueOf(f[5]));
        }
    }
    public record BattlePlayerEntry(String nickname,Character character,int hp,int maxHp,int shield,
                                    int buff,int energy,int handSize,int deckSize,int discardSize,String state) {
        public String encode() { return join(nickname,character,hp,maxHp,shield,buff,energy,handSize,deckSize,discardSize,state); }
        public static BattlePlayerEntry decode(String text) {
            String[] f=fields(text,11);
            return new BattlePlayerEntry(f[0],Character.valueOf(f[1]),number(f[2]),number(f[3]),number(f[4]),
                number(f[5]),number(f[6]),number(f[7]),number(f[8]),number(f[9]),f[10]);
        }
        public static String encodeList(List<BattlePlayerEntry> entries) { return encodeEntries(entries,BattlePlayerEntry::encode); }
        public static List<BattlePlayerEntry> decodeList(String text) { return decodeEntries(text,BattlePlayerEntry::decode); }
    }
    /** 손패 또는 덱 한 장. 카드 키의 + 개수로 강화 단계를 보존한다. */
    public record HandCard(String id, CardRef card) {
        public HandCard(String id,CardKind kind) { this(id,kind,false); }
        public HandCard(String id, CardKind kind, boolean upgraded) { this(id, new CardRef(kind, upgraded)); }
        public CardKind kind() { return card.kind(); }
        public boolean upgraded() { return card.upgraded(); }
        public String encode() { return join(id,card().key()); }
        public static HandCard decode(String text) { String[] f=fields(text,2); return new HandCard(f[0],CardRef.parse(f[1])); }
        public static String encodeList(List<HandCard> entries) { return encodeEntries(entries,HandCard::encode); }
        public static List<HandCard> decodeList(String text) { return decodeEntries(text,HandCard::decode); }
    }
    /** kind는 기록용 BLOCKED/ENERGY도 포함하므로 카드 EffectKind와 별개다. */
    public record EffectEntry(String target,String kind,int amount) {
        public String encode() { return join(target,kind,amount); }
        public static EffectEntry decode(String text) { String[] f=fields(text,3); return new EffectEntry(f[0],f[1],number(f[2])); }
        public static String encodeList(List<EffectEntry> entries) { return encodeEntries(entries,EffectEntry::encode); }
        public static List<EffectEntry> decodeList(String text) { return decodeEntries(text,EffectEntry::decode); }
    }
    static String[] fields(String text,int count) {
        if (text==null) throw new IllegalArgumentException("목록이 없습니다");
        String[] fields=text.split(":",-1);
        if (fields.length!=count) throw new IllegalArgumentException("목록 칸 수가 올바르지 않습니다");
        for(String field:fields) validateField(field);
        return fields;
    }
    static int number(String text) { return Integer.parseInt(text); }
    static void validateField(String field) {
        if (field.isEmpty() || field.indexOf(':')>=0 || field.indexOf(',')>=0 || field.indexOf('|')>=0
                || field.indexOf('\n')>=0 || field.indexOf('\r')>=0)
            throw new IllegalArgumentException("목록 항목이 올바르지 않습니다");
    }
    static String join(Object... values) {
        return Arrays.stream(values).map(value->{
            if(value==null) throw new IllegalArgumentException("목록 항목이 없습니다");
            String field=value.toString(); validateField(field); return field;
        }).collect(Collectors.joining(":"));
    }
    static <T> String encodeEntries(List<T> entries,Function<T,String> encoder) {
        return entries.stream().map(encoder).collect(Collectors.joining(","));
    }
    static <T> List<T> decodeEntries(String text,Function<String,T> decoder) {
        if(text==null) throw new IllegalArgumentException("목록이 없습니다");
        if(text.isEmpty()) return List.of();
        return Arrays.stream(text.split(",",-1)).map(decoder).toList();
    }
}
