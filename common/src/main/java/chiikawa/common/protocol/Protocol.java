package chiikawa.common.protocol;

import java.util.Optional;
import java.util.regex.Pattern;

/** 통신 규약의 상수와 닉네임 규칙. specs/016-ts-run-variety/contracts/run-variety.md 참고. */
public final class Protocol {

    public static final int VERSION = 10;
    public static final int RESUME_SECONDS = 60;
    public static final int DEFAULT_PORT = 5001;
    public static final int MAX_LINE_BYTES = 1024;
    public static final int MAX_PLAYERS = 3;
    public static final int MAX_NICKNAME_LENGTH = 12;
    // 채팅 제한은 연결 확인 신호와 독립이다.
    public static final int MAX_CHAT_LENGTH = 200;
    public static final long CHAT_INTERVAL_MS = 1000;
    public static final int CHAT_HISTORY_LIMIT = 100;

    // 한글·영문·숫자·밑줄만 허용해서 메시지 구분 기호(| = , : 줄바꿈)가 닉네임에 들어가지 않게 한다.
    private static final Pattern NICKNAME =
            Pattern.compile("[\\p{IsHangul}A-Za-z0-9_]{1," + MAX_NICKNAME_LENGTH + "}");

    private Protocol() {
    }

    /** 앞뒤 공백을 지운 닉네임이 규칙(1~12자, 한글·영문·숫자·_)에 맞으면 돌려주고, 아니면 빈 값. */
    public static Optional<String> normalizeNickname(String nickname) {
        if (nickname == null) {
            return Optional.empty();
        }
        String trimmed = nickname.strip();
        return NICKNAME.matcher(trimmed).matches() ? Optional.of(trimmed) : Optional.empty();
    }
}
