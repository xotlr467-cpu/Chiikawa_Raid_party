package chiikawa.common.protocol;

import java.util.List;

/** 005 채팅 계약. 서버 검증과 클라이언트 입력 안내에서 함께 사용한다. */
public final class ChatRules {
    public static final List<String> QUICK_SIGNALS = List.of("내가 막을게", "회복 필요해", "공격할게", "좋아!");

    private ChatRules() {}

    public static String normalize(String text) { return text.strip(); }

    /** 유효하면 null, 아니면 안내할 거절 코드. 길이는 유니코드 코드 포인트로 센다. */
    public static RejectCode validate(String text) {
        if (text == null || text.indexOf('|') >= 0 || text.codePoints().anyMatch(Character::isISOControl)) {
            return RejectCode.BAD_FORMAT;
        }
        String normalized = normalize(text);
        if (normalized.isEmpty()) return RejectCode.CHAT_EMPTY;
        if (normalized.codePointCount(0, normalized.length()) > Protocol.MAX_CHAT_LENGTH) return RejectCode.CHAT_TOO_LONG;
        return null;
    }
}
