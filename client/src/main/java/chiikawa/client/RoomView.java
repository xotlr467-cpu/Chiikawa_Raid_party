package chiikawa.client;

import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import java.util.List;

/** 서버에서 받은 상태만 보관한다. 수신 스레드와 화면 사이의 접근을 동기화한다. */
public final class RoomView {
    private String nickname;
    private String phase = "WAITING";
    private List<PlayerEntry> players = List.of();

    public synchronized void accept(Message message) {
        switch (message.type()) {
            case WELCOME -> nickname = required(message, Message.NICKNAME);
            case ROOM_STATE -> {
                String nextPhase = required(message, Message.PHASE);
                if (!nextPhase.equals("WAITING") && !nextPhase.equals("IN_GAME")) {
                    throw new IllegalArgumentException("알 수 없는 방 상태입니다");
                }
                List<PlayerEntry> nextPlayers = PlayerEntry.decodeList(required(message, Message.PLAYERS));
                phase = nextPhase;
                players = nextPlayers;
            }
            default -> { /* 요청만으로 화면의 상태를 바꾸지 않는다. */ }
        }
    }

    public synchronized String nickname() { return nickname; }
    public synchronized String phase() { return phase; }
    public synchronized List<PlayerEntry> players() { return players; }

    private static String required(Message message, String key) {
        return message.field(key).orElseThrow(() -> new IllegalArgumentException("필수 항목이 없습니다: " + key));
    }
}
