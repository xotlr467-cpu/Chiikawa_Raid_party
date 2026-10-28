package chiikawa.common.protocol;

import chiikawa.common.model.Character;
import java.util.ArrayList;
import java.util.List;

/**
 * players 목록의 한 칸. 형식은 {@code 닉네임:캐릭터:준비}이다.
 * 캐릭터가 없으면 {@code -}, 준비는 {@code READY} 또는 {@code WAIT}.
 *
 * @param character 고른 캐릭터. 아직 고르지 않았으면 null
 */
public record PlayerEntry(String nickname, Character character, boolean ready) {

    private static final String NO_CHARACTER = "-";
    private static final String READY = "READY";
    private static final String WAIT = "WAIT";

    public String encode() {
        String characterPart = character == null ? NO_CHARACTER : character.name();
        return nickname + ":" + characterPart + ":" + (ready ? READY : WAIT);
    }

    /** {@code 닉네임:캐릭터:준비} 한 칸을 해석한다. 형식이 틀리면 IllegalArgumentException. */
    public static PlayerEntry decode(String text) {
        String[] parts = text.split(":", -1);
        if (parts.length != 3 || parts[0].isEmpty()) {
            throw new IllegalArgumentException("플레이어 형식이 올바르지 않습니다: " + text);
        }
        Character character = null;
        if (!parts[1].equals(NO_CHARACTER)) {
            character = Character.fromName(parts[1])
                    .orElseThrow(() -> new IllegalArgumentException("없는 캐릭터입니다: " + text));
        }
        boolean ready = switch (parts[2]) {
            case READY -> true;
            case WAIT -> false;
            default -> throw new IllegalArgumentException("준비 상태가 올바르지 않습니다: " + text);
        };
        return new PlayerEntry(parts[0], character, ready);
    }

    /** 목록을 {@code ,}로 잇는다. 빈 목록은 빈 문자열. */
    public static String encodeList(List<PlayerEntry> players) {
        List<String> parts = new ArrayList<>(players.size());
        for (PlayerEntry player : players) {
            parts.add(player.encode());
        }
        return String.join(",", parts);
    }

    /** {@code ,}로 이은 목록을 순서대로 해석한다. 빈 문자열은 빈 목록. */
    public static List<PlayerEntry> decodeList(String text) {
        if (text.isEmpty()) {
            return List.of();
        }
        List<PlayerEntry> players = new ArrayList<>();
        for (String part : text.split(",", -1)) {
            players.add(decode(part));
        }
        return List.copyOf(players);
    }
}
