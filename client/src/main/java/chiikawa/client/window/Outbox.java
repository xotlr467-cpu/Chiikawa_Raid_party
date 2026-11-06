package chiikawa.client.window;

import chiikawa.common.protocol.Message;

/**
 * GameSession이 서버로 보내는 길. 창에서는 보내기 전용 스레드로 넘기고, 시험에서는 기록만 한다.
 * 화면 스레드를 막지 않도록 구현은 기다리지 않고 바로 돌아와야 한다.
 */
public interface Outbox {
    void send(Message message);

    /** 연결을 닫는다. 끊김 알림은 오지 않는다. */
    void close();
}
