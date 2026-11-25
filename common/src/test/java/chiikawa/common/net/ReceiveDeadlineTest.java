package chiikawa.common.net;

import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

class ReceiveDeadlineTest {
    @Test void receivingAndDisconnectQueueSubmissionAreSerialized() throws Exception {
        var clock = new AtomicLong(); var order = new CopyOnWriteArrayList<String>();
        var receiving = new CountDownLatch(1); var release = new CountDownLatch(1);
        try (var deadline = new ReceiveDeadline(10, () -> order.add("disconnect"), clock::get);
             var executor = Executors.newFixedThreadPool(2)) {
            var receive = executor.submit(() -> deadline.received(() -> {
                receiving.countDown();
                try { assertTrue(release.await(2, TimeUnit.SECONDS)); }
                catch (InterruptedException e) { throw new AssertionError(e); }
                order.add("message");
            }));
            assertTrue(receiving.await(2, TimeUnit.SECONDS)); clock.set(TimeUnit.MILLISECONDS.toNanos(10));
            var expire = executor.submit(deadline::check); release.countDown();
            receive.get(2, TimeUnit.SECONDS); expire.get(2, TimeUnit.SECONDS);
            assertEquals(java.util.List.of("message", "disconnect"), order);
        }
    }
    @Test void receiveRestartsDeadlineAndExpiryRunsOnce() {
        var clock = new AtomicLong(); var expired = new AtomicInteger();
        try (var deadline = new ReceiveDeadline(100, expired::incrementAndGet, clock::get)) {
            clock.set(TimeUnit.MILLISECONDS.toNanos(99)); deadline.check();
            assertEquals(0, expired.get()); deadline.received();
            clock.set(TimeUnit.MILLISECONDS.toNanos(100)); deadline.check();
            assertEquals(0, expired.get());
            clock.set(TimeUnit.MILLISECONDS.toNanos(199)); deadline.check();
            deadline.received(); deadline.check();
            assertEquals(1, expired.get());
        }
    }
    @Test void closeCancelsDeadline() {
        var clock = new AtomicLong(); var expired = new AtomicInteger();
        var deadline = new ReceiveDeadline(10, expired::incrementAndGet, clock::get);
        deadline.close(); clock.set(Long.MAX_VALUE); deadline.check();
        assertEquals(0, expired.get());
    }
    @Test void expiredDeadlineCannotSubmitLateGameWork() {
        var clock = new AtomicLong(); var actions = new AtomicInteger();
        try (var deadline = new ReceiveDeadline(10, () -> {}, clock::get)) {
            deadline.received(actions::incrementAndGet);
            clock.set(TimeUnit.MILLISECONDS.toNanos(10)); deadline.check();
            deadline.received(actions::incrementAndGet);
            assertEquals(1, actions.get());
        }
    }
}
