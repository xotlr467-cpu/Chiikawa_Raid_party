package chiikawa.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(10)
class ScheduledTurnTimerTest {

    private static final long DELAY_MS = 200;
    /** 터지지 않아야 하는 시험에서 지켜보는 시간. 지연보다 충분히 길다. */
    private static final long QUIET_MS = 500;

    private final BlockingQueue<Long> fired = new LinkedBlockingQueue<>();
    private final AtomicReference<Thread> timerThread = new AtomicReference<>();
    private ScheduledTurnTimer timer;

    @BeforeEach
    void setUp() {
        timer = new ScheduledTurnTimer(turnSeq -> {
            timerThread.set(Thread.currentThread());
            fired.add(turnSeq);
        });
    }

    @AfterEach
    void tearDown() {
        timer.close();
    }

    private Long awaitFired() throws InterruptedException {
        return fired.poll(2, TimeUnit.SECONDS);
    }

    private Long quietPeriod() throws InterruptedException {
        return fired.poll(QUIET_MS, TimeUnit.MILLISECONDS);
    }

    @Test
    void firesOnceWithTurnSeqAfterDelay() throws Exception {
        long startedAt = System.nanoTime();
        timer.schedule(7, DELAY_MS);

        assertEquals(7L, awaitFired());
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt) >= DELAY_MS,
                "지연 시간 전에 터지면 안 된다");
        assertNull(quietPeriod(), "한 번만 터져야 한다");
    }

    @Test
    void runsOnItsOwnThreadNotTheCaller() throws Exception {
        timer.schedule(1, 1);

        assertEquals(1L, awaitFired());
        assertFalse(Thread.currentThread() == timerThread.get());
    }

    @Test
    void cancelStopsPendingTimeout() throws Exception {
        timer.schedule(1, DELAY_MS);
        timer.cancel();

        assertNull(quietPeriod());
    }

    @Test
    void cancelWithNothingScheduledDoesNothing() {
        timer.cancel();
        timer.cancel();
    }

    @Test
    void scheduleReplacesPreviousTimeout() throws Exception {
        timer.schedule(1, DELAY_MS);
        timer.schedule(2, DELAY_MS);

        assertEquals(2L, awaitFired());
        assertNull(quietPeriod(), "이전 예약은 취소되어야 한다");
    }

    @Test
    void canScheduleAgainAfterFiringAndCancelling() throws Exception {
        timer.schedule(1, 1);
        assertEquals(1L, awaitFired());

        timer.schedule(2, DELAY_MS);
        timer.cancel();
        timer.schedule(3, 1);

        assertEquals(3L, awaitFired());
    }

    @Test
    void closeEndsTimerThread() throws Exception {
        timer.schedule(1, 1);
        assertEquals(1L, awaitFired());
        Thread thread = timerThread.get();
        assertNotNull(thread);

        timer.close();

        thread.join(2000);
        assertFalse(thread.isAlive(), "close 뒤에는 타이머 스레드가 끝나야 한다");
    }

    @Test
    void closeStopsPendingTimeout() throws Exception {
        timer.schedule(1, DELAY_MS);
        timer.close();

        assertNull(quietPeriod());
    }

    @Test
    void callsAfterCloseAreIgnored() throws Exception {
        timer.close();
        timer.close();

        timer.schedule(1, 1);
        timer.cancel();

        assertNull(quietPeriod());
    }
}
