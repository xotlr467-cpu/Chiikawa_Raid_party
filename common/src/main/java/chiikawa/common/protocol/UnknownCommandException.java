package chiikawa.common.protocol;

/** 형식은 올바르지만 지원하지 않는 메시지 종류이다. */
public class UnknownCommandException extends IllegalArgumentException {
    public UnknownCommandException(String command) {
        super("알 수 없는 요청입니다: " + command);
    }
}
