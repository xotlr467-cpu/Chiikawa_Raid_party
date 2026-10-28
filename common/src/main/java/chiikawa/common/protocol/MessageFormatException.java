package chiikawa.common.protocol;

/** 한 줄 메시지가 통신 규약의 형식을 지키지 않을 때 발생한다. */
public class MessageFormatException extends IllegalArgumentException {
    public MessageFormatException(String message) {
        super(message);
    }
}
