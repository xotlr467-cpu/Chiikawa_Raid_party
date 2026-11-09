package chiikawa.server.run;

import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RejectCode;
import java.util.List;

/** 판이 요청 하나를 처리한 결과. GameLoop는 Accepted의 메시지를 담긴 순서대로 보내기만 한다. */
public sealed interface RunResult {

    /** 요청 거절. 요청자에게만 REJECT를 보낸다. */
    record Rejected(RejectCode code) implements RunResult {
    }

    /** 요청 성공. 상태가 바뀌지 않았으면 비어 있다. 순서는 004 contracts "보내는 순서"를 따른다. */
    record Accepted(List<Outgoing> messages) implements RunResult {
        public Accepted {
            messages = List.copyOf(messages);
        }

        static Accepted unchanged() {
            return new Accepted(List.of());
        }
    }

    /**
     * 보낼 메시지 하나.
     *
     * @param to 받을 사람의 닉네임. 모두에게 보내면 null
     */
    record Outgoing(String to, Message message) {
        public static Outgoing all(Message message) {
            return new Outgoing(null, message);
        }

        public static Outgoing to(String nickname, Message message) {
            return new Outgoing(nickname, message);
        }

        public boolean toAll() {
            return to == null;
        }
    }
}
