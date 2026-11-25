package chiikawa.client.window;

import chiikawa.client.window.GameSession.ChatEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 채팅 목록의 접힘/펼침, 안 읽은 글 수, 접힌 동안 받은 새 글 (007 data-model 3번).
 * 화면 요소를 갖지 않아 화면 없이 시험한다. 창의 화면 스레드에서만 쓴다.
 */
final class ChatFold {
    /** 접힌 동안 받은 새 글을 기억하는 최대 개수. */
    static final int FRESH_LIMIT = 3;

    private boolean expanded;
    private int unread;
    private final List<ChatEntry> fresh = new ArrayList<>();
    private int lastReceived;

    /**
     * GameSession의 채팅 상태를 맞춘다. 화면을 다시 그릴 때마다 부른다.
     *
     * @return 접힌 상태에서 새 글을 받았으면 true (새 글 강조 시간을 다시 센다)
     */
    boolean sync(boolean joined, int received, List<ChatEntry> entries, String me) {
        if (!joined) {
            reset(received);
            return false;
        }
        if (received < lastReceived) {
            // 접속 화면을 거치지 않고 새 방 기록으로 바뀌었다. 처음부터 다시 센다.
            reset(0);
        }
        int count = Math.min(received - lastReceived, entries.size());
        lastReceived = received;
        if (count <= 0) {
            return false;
        }
        if (expanded) {
            unread = 0;
            return false;
        }
        for (ChatEntry entry : entries.subList(entries.size() - count, entries.size())) {
            if (!Objects.equals(entry.nickname(), me)) {
                unread++;
            }
            fresh.add(entry);
        }
        while (fresh.size() > FRESH_LIMIT) {
            fresh.removeFirst();
        }
        return true;
    }

    void expand() {
        expanded = true;
        unread = 0;
        fresh.clear();
    }

    void collapse() {
        expanded = false;
    }

    /** 새 글 강조 시간이 끝났다. 안 읽은 수는 그대로 둔다. */
    void clearFresh() {
        fresh.clear();
    }

    boolean expanded() {
        return expanded;
    }

    int unread() {
        return unread;
    }

    List<ChatEntry> fresh() {
        return List.copyOf(fresh);
    }

    private void reset(int received) {
        expanded = false;
        unread = 0;
        fresh.clear();
        lastReceived = received;
    }
}
