package chiikawa.client.window;

import java.util.Objects;

/**
 * 화면 위쪽에 잠깐 보이는 알림 한 줄 (data-model 4번). 한 번에 하나만 보인다.
 * 일반 알림은 4초 뒤 사라지고, DISCONNECTED는 다시 접속할 때까지 남는다.
 */
public record Notice(String text, Kind kind) {
    public enum Kind { REJECT, DISCONNECTED, INFO, RELIC, AMBUSH_BYPASS, AMBUSH_FIGHT }

    public Notice {
        Objects.requireNonNull(text);
        Objects.requireNonNull(kind);
    }

    /** 잠시 뒤 저절로 사라지는 알림인지. */
    public boolean expires() { return kind != Kind.DISCONNECTED; }
}
