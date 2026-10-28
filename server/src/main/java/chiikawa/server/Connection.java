package chiikawa.server;

import chiikawa.common.protocol.Message;

/**
 * GameLoop가 보는 클라이언트 연결 하나. 실제 소켓 연결은 ClientSession이 구현한다.
 * 두 메서드 모두 막히지 않아야 한다(보낼 큐에 넣기만 한다).
 */
public interface Connection {

    /** 메시지를 보낼 큐에 넣는다. */
    void send(Message message);

    /** 이미 큐에 넣은 메시지를 다 보낸 뒤 연결을 닫는다. */
    void closeAfterFlush();

    /** 로그에 쓸 연결 이름 (예: 상대 주소). */
    default String describe() {
        return "연결";
    }
}
