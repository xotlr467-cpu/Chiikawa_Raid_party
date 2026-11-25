package chiikawa.common.net;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** 완성 줄의 수신과 마감 판정을 같은 잠금으로 직렬화한다. 게임 상태는 알지 못한다. */
public final class ReceiveDeadline implements AutoCloseable {
    private final long timeoutNanos;
    private final long checkMs;
    private final Runnable onExpired;
    private final LongSupplier clock;
    private long lastReceived;
    private boolean closed;
    private ScheduledExecutorService executor;

    public ReceiveDeadline(long timeoutMs, Runnable onExpired) {
        this(timeoutMs, onExpired, System::nanoTime);
    }

    ReceiveDeadline(long timeoutMs, Runnable onExpired, LongSupplier clock) {
        if (timeoutMs <= 0 || timeoutMs > Long.MAX_VALUE / 1_000_000) {
            throw new IllegalArgumentException("제한 시간 범위 오류");
        }
        this.timeoutNanos = TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        this.checkMs = Math.max(1, Math.min(1000, timeoutMs / 4));
        this.onExpired = onExpired;
        this.clock = clock;
        this.lastReceived = clock.getAsLong();
    }

    public synchronized void start() {
        if (closed || executor != null) return;
        executor = Executors.newSingleThreadScheduledExecutor(task -> {
            var thread = new Thread(task, "receive-deadline");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::check, checkMs, checkMs, TimeUnit.MILLISECONDS);
    }

    public synchronized void received() {
        if (!closed) lastReceived = clock.getAsLong();
    }

    /** 수신 처리의 큐 등록까지 마감과 한 작업으로 묶어 종료 뒤 재입장을 막는다. */
    public synchronized void received(Runnable action) {
        if (closed) return;
        lastReceived = clock.getAsLong();
        action.run();
    }

    synchronized void check() {
        if (!closed && clock.getAsLong() - lastReceived >= timeoutNanos) {
            close();
            onExpired.run();
        }
    }

    @Override public synchronized void close() {
        closed = true;
        if (executor != null) executor.shutdownNow();
    }
}
