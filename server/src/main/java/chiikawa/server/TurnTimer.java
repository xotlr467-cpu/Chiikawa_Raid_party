package chiikawa.server;

/**
 * 플레이어 차례의 제한 시간을 재는 타이머. 시험에서는 가짜 타이머로 바꿔 끼운다.
 * 시간이 다 되면 만들 때 받은 작업을 turnSeq와 함께 부른다.
 */
public interface TurnTimer extends AutoCloseable {

    /** 지난 예약을 취소하고 새로 예약한다. */
    void schedule(long turnSeq, long delayMs);

    /** 지금 예약을 취소한다. 예약이 없으면 아무 일도 하지 않는다. */
    void cancel();

    /** 예약을 취소하고 타이머를 끝낸다. 이후 호출은 무시한다. */
    @Override
    void close();
}
