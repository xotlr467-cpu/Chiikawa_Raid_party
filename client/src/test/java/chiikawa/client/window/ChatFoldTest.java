package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.client.window.GameSession.ChatEntry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChatFoldTest {
    private final ChatFold fold = new ChatFold();
    private final List<ChatEntry> entries = new ArrayList<>();
    private int received;

    private boolean receive(String nickname, String text) {
        entries.add(new ChatEntry(nickname, text));
        if (entries.size() > 100) entries.removeFirst();
        received++;
        return fold.sync(true, received, List.copyOf(entries), "태식");
    }

    @Test void startsFoldedWithNothingUnread() {
        fold.sync(true, 0, List.of(), "태식");
        assertFalse(fold.expanded());
        assertEquals(0, fold.unread());
        assertTrue(fold.fresh().isEmpty());
    }

    @Test void foldedCountsOnlyOtherPeopleAndShowsTheLastThree() {
        fold.sync(true, 0, List.of(), "태식");
        assertTrue(receive("지용", "1"));
        assertTrue(receive("태식", "내 글"));
        receive("우사", "2");
        receive("지용", "3");
        assertEquals(3, fold.unread());
        assertEquals(List.of(new ChatEntry("태식", "내 글"), new ChatEntry("우사", "2"), new ChatEntry("지용", "3")),
                fold.fresh());
    }

    @Test void syncWithoutNewMessagesKeepsFreshMessages() {
        receive("지용", "1");
        assertFalse(fold.sync(true, received, List.copyOf(entries), "태식"));
        assertEquals(1, fold.fresh().size());
        fold.clearFresh();
        assertTrue(fold.fresh().isEmpty());
        assertEquals(1, fold.unread());
    }

    @Test void expandingReadsEverythingAndClearsFresh() {
        receive("지용", "1");
        fold.expand();
        assertTrue(fold.expanded());
        assertEquals(0, fold.unread());
        assertTrue(fold.fresh().isEmpty());
        assertFalse(receive("지용", "2"));
        assertEquals(0, fold.unread());
        assertTrue(fold.fresh().isEmpty());
        fold.collapse();
        assertFalse(fold.expanded());
        receive("지용", "3");
        assertEquals(1, fold.unread());
    }

    @Test void leavingTheRoomResetsEverything() {
        receive("지용", "1");
        fold.expand();
        fold.collapse();
        receive("지용", "2");
        fold.sync(false, 0, List.of(), null);
        assertFalse(fold.expanded());
        assertEquals(0, fold.unread());
        assertTrue(fold.fresh().isEmpty());
        entries.clear();
        received = 0;
        receive("지용", "새 방");
        assertEquals(1, fold.unread());
    }

    @Test void countsStayRightAfterTheHistoryLimit() {
        for (int i = 0; i < 100; i++) receive("지용", "글" + i);
        fold.expand();
        fold.collapse();
        receive("지용", "글100");
        receive("지용", "글101");
        assertEquals(2, fold.unread());
        assertEquals(new ChatEntry("지용", "글101"), fold.fresh().getLast());
    }

    @Test void sessionResetWithoutSeeingTheConnectScreenStartsOver() {
        receive("지용", "1");
        receive("지용", "2");
        entries.clear();
        entries.add(new ChatEntry("우사", "다른 방"));
        assertTrue(fold.sync(true, 1, List.copyOf(entries), "태식"));
        assertEquals(1, fold.unread());
        assertEquals(List.of(new ChatEntry("우사", "다른 방")), fold.fresh());
    }
}
