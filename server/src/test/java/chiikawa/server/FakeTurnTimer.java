package chiikawa.server;

import java.util.function.LongConsumer;

/** 예약 내용만 기억하는 가짜 타이머. 시험이 fire()로 시간 초과를 바로 일으킨다. */
final class FakeTurnTimer implements TurnTimer {

    private final LongConsumer onTimeout;
    private Long scheduledTurnSeq;
    private long scheduledDelayMs;
    private boolean closed;

    FakeTurnTimer(LongConsumer onTimeout) {
        this.onTimeout = onTimeout;
    }

    @Override
    public synchronized void schedule(long turnSeq, long delayMs) {
        scheduledTurnSeq = turnSeq;
        scheduledDelayMs = delayMs;
    }

    @Override
    public synchronized void cancel() {
        scheduledTurnSeq = null;
    }

    @Override
    public synchronized void close() {
        scheduledTurnSeq = null;
        closed = true;
    }

    /** 지금 예약을 터뜨린다. 예약이 없으면 시험을 잘못 쓴 것이므로 실패시킨다. */
    void fire() {
        long turnSeq;
        synchronized (this) {
            if (scheduledTurnSeq == null) {
                throw new IllegalStateException("예약이 없습니다");
            }
            turnSeq = scheduledTurnSeq;
            scheduledTurnSeq = null;
        }
        onTimeout.accept(turnSeq);
    }

    /** 지금 예약된 turnSeq. 없으면 null. */
    synchronized Long scheduledTurnSeq() {
        return scheduledTurnSeq;
    }

    synchronized long scheduledDelayMs() {
        return scheduledDelayMs;
    }

    synchronized boolean isClosed() {
        return closed;
    }
}
