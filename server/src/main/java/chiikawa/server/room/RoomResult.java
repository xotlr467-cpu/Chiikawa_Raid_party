package chiikawa.server.room;

import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RejectCode;
import java.util.List;

/** 방이 요청 하나를 처리한 결과. 무엇을 누구에게 보낼지는 GameLoop가 이 결과를 보고 정한다. */
public sealed interface RoomResult {

    /**
     * 요청 거절. 요청자에게만 REJECT를 보낸다.
     *
     * @param closeConnection REJECT를 보낸 뒤 연결을 닫아야 하는지
     */
    record Rejected(RejectCode code, boolean closeConnection) implements RoomResult {
    }

    /**
     * 요청 성공. 상태가 바뀌지 않았으면 두 목록 모두 비어 있다.
     *
     * @param toRequester 요청자 본인에게만 먼저 보낼 메시지 (예: WELCOME)
     * @param toAll       방에 있는 모두에게 보낼 메시지 (ROOM_STATE, 이어서 GAME_START)
     */
    record Accepted(List<Message> toRequester, List<Message> toAll) implements RoomResult {

        public Accepted {
            toRequester = List.copyOf(toRequester);
            toAll = List.copyOf(toAll);
        }

        static Accepted unchanged() {
            return new Accepted(List.of(), List.of());
        }
    }

    static Rejected reject(RejectCode code) {
        return new Rejected(code, false);
    }

    static Rejected rejectAndClose(RejectCode code) {
        return new Rejected(code, true);
    }
}
