package chiikawa.client;

import chiikawa.common.model.Difficulty;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import java.util.List;

/** 서버에서 받은 상태만 보관한다. 수신 스레드와 화면 사이의 접근을 동기화한다. */
public final class RoomView {
    private String nickname;
    private String phase = "WAITING";
    private List<PlayerEntry> players = List.of();
    private String leader = "";
    private Difficulty difficulty = Difficulty.DEFAULT;

    public synchronized void accept(Message message) {
        switch (message.type()) {
            case WELCOME -> nickname = required(message, Message.NICKNAME);
            case ROOM_STATE -> {
                String nextPhase = required(message, Message.PHASE);
                if (!nextPhase.equals("WAITING") && !nextPhase.equals("IN_GAME")) {
                    throw new IllegalArgumentException("알 수 없는 방 상태입니다");
                }
                List<PlayerEntry> nextPlayers = PlayerEntry.decodeList(required(message, Message.PLAYERS));
                // 012: 방장은 서버가 정한다. 목록에 없는 방장은 읽을 수 없는 상태로 본다.
                String nextLeader = required(message, Message.LEADER);
                boolean validLeader = nextPlayers.isEmpty() ? nextLeader.isEmpty()
                        : nextPlayers.stream().anyMatch(player -> player.nickname().equals(nextLeader));
                if (!validLeader) {
                    throw new IllegalArgumentException("방장이 참가자 목록에 없습니다");
                }
                // 019: 항목이 없으면(기존 서버·보통) 보통으로 본다.
                Difficulty nextDifficulty = message.field(Message.DIFFICULTY)
                        .map(name -> Difficulty.fromName(name)
                                .orElseThrow(() -> new IllegalArgumentException("알 수 없는 난이도입니다")))
                        .orElse(Difficulty.DEFAULT);
                phase = nextPhase;
                players = nextPlayers;
                leader = nextLeader;
                difficulty = nextDifficulty;
            }
            default -> { /* 요청만으로 화면의 상태를 바꾸지 않는다. */ }
        }
    }

    public synchronized String nickname() { return nickname; }
    public synchronized String phase() { return phase; }
    public synchronized List<PlayerEntry> players() { return players; }
    /** 서버가 알려 준 방장 닉네임. 아직 모르면 빈 문자열. */
    public synchronized String leader() { return leader; }
    public synchronized boolean isLeader() { return nickname != null && nickname.equals(leader); }
    /** 019: 서버가 알려 준 난이도. */
    public synchronized Difficulty difficulty() { return difficulty; }
    /** 019: 내가 방장이고 로비에서 기다리는 중이라 난이도를 바꿀 수 있는지. 실제 검사는 서버가 한다. */
    public synchronized boolean canChangeDifficulty() { return isLeader() && "WAITING".equals(phase); }

    /**
     * 내가 방장이고, 대기 중인 방의 1~3명 모두가 캐릭터를 고르고 준비했는지. 화면에 시작을 보일지만 정하며,
     * 실제 시작 여부는 서버가 다시 검사한다.
     */
    public synchronized boolean canStart() {
        return isLeader() && "WAITING".equals(phase) && !players.isEmpty()
                && players.stream().allMatch(player -> player.ready() && player.character() != null);
    }

    private static String required(Message message, String key) {
        return message.field(key).orElseThrow(() -> new IllegalArgumentException("필수 항목이 없습니다: " + key));
    }
}
