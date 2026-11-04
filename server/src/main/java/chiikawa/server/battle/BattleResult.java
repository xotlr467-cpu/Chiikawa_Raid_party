package chiikawa.server.battle;

import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RejectCode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 전투가 요청 하나를 처리한 결과. 누구에게 어떻게 보낼지는 GameLoop가 이 결과를 보고 정한다. */
public sealed interface BattleResult {

    /** 요청 거절. 요청자에게만 REJECT를 보낸다. */
    record Rejected(RejectCode code) implements BattleResult {
    }

    /**
     * 요청 성공. 상태가 바뀌지 않았으면 모두 비어 있다.
     * 보내는 순서는 logs(모두) → hands(닉네임별 본인) → toAll(모두)이다.
     *
     * @param logs  BATTLE_LOG 목록
     * @param toAll BATTLE_STATE, 끝났으면 이어서 BATTLE_END
     * @param hands 손패가 바뀐 사람의 닉네임별 HAND. 넣은 순서를 지킨다
     */
    record Accepted(List<Message> logs, List<Message> toAll, Map<String, Message> hands)
            implements BattleResult {

        public Accepted {
            logs = List.copyOf(logs);
            toAll = List.copyOf(toAll);
            hands = Collections.unmodifiableMap(new LinkedHashMap<>(hands));
        }

        static Accepted unchanged() {
            return new Accepted(List.of(), List.of(), Map.of());
        }
    }
}
