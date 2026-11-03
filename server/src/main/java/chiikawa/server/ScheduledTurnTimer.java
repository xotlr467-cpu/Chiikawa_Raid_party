package chiikawa.server;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.LongConsumer;

/**
 * 타이머 스레드 하나로 제한 시간을 잰다. 터지면 받은 작업을 부르기만 하고 게임 상태는 만지지 않는다.
 * 실제 서버에서 그 작업은 게임 스레드 큐에 넣는 일이다. 취소가 늦어 이미 큐에 들어갔어도
 * 게임 스레드가 turnSeq를 비교해 지난 턴의 시간 초과를 무시한다 (research.md 4번).
 */
public final class ScheduledTurnTimer implements TurnTimer {

    private final LongConsumer onTimeout;
    private final ScheduledExecutorService executor;
    private ScheduledFuture<?> pending;

    /** @param onTimeout 시간이 다 되면 타이머 스레드에서 turnSeq와 함께 부를 작업 */
    public ScheduledTurnTimer(LongConsumer onTimeout) {
        this.onTimeout = onTimeout;
        this.executor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "turn-timer");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public synchronized void schedule(long turnSeq, long delayMs) {
        if (executor.isShutdown()) {
            return;
        }
        cancel();
        pending = executor.schedule(() -> onTimeout.accept(turnSeq), delayMs, TimeUnit.MILLISECONDS);
    }

    @Override
    public synchronized void cancel() {
        if (pending != null) {
            pending.cancel(false);
            pending = null;
        }
    }

    @Override
    public synchronized void close() {
        cancel();
        executor.shutdownNow();
    }
}
