package chiikawa.server.room;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RejectCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 하나뿐인 방의 규칙. 소켓과 스레드를 모르는 순수 로직이며, 게임 스레드(GameLoop)에서만 호출한다.
 * 요청별 검사 순서와 거절 코드는 specs/001-ts-room-lobby/data-model.md를 그대로 따른다.
 *
 * <p>요청자 닉네임이 null이면 아직 입장하지 않은 연결이라는 뜻이다.
 */
public final class Room {

    private RoomPhase phase = RoomPhase.WAITING;
    private final List<Player> players = new ArrayList<>();

    public RoomPhase phase() {
        return phase;
    }

    /** Completed-run reset; deliberately does not call changed(), which could auto-start. */
    public void returnToLobby() {
        phase = RoomPhase.WAITING;
        players.forEach(player -> player.setReady(false));
    }

    /** 들어온 순서대로의 플레이어 목록. */
    public List<PlayerEntry> players() {
        return players.stream().map(Player::toEntry).toList();
    }

    /** 플레이어의 순서(1부터). 방에 없으면 IllegalArgumentException. */
    public int joinOrderOf(String nickname) {
        return find(nickname)
                .map(Player::joinOrder)
                .orElseThrow(() -> new IllegalArgumentException("방에 없는 플레이어: " + nickname));
    }

    /** 현재 방 상태를 담은 ROOM_STATE 메시지. */
    public Message snapshot() {
        return Message.roomState(phase.name(), players());
    }

    /**
     * 입장 요청 (HELLO).
     *
     * @param alreadyJoined 이 연결이 이미 입장했는지
     * @param version       HELLO의 version 항목 (없으면 null)
     * @param nickname      HELLO의 nickname 항목 (없으면 null)
     */
    public RoomResult join(boolean alreadyJoined, String version, String nickname) {
        if (alreadyJoined) {
            return RoomResult.reject(RejectCode.ALREADY_JOINED);
        }
        if (!String.valueOf(Protocol.VERSION).equals(version)) {
            return RoomResult.rejectAndClose(RejectCode.VERSION_MISMATCH);
        }
        Optional<String> normalized = Protocol.normalizeNickname(nickname);
        if (normalized.isEmpty()) {
            return RoomResult.reject(RejectCode.NICKNAME_INVALID);
        }
        if (phase == RoomPhase.IN_GAME) {
            return RoomResult.rejectAndClose(RejectCode.GAME_IN_PROGRESS);
        }
        if (players.size() >= Protocol.MAX_PLAYERS) {
            return RoomResult.rejectAndClose(RejectCode.ROOM_FULL);
        }
        String name = normalized.get();
        if (find(name).isPresent()) {
            return RoomResult.reject(RejectCode.NICKNAME_TAKEN);
        }

        players.add(new Player(name, players.size() + 1));
        return changed(List.of(Message.welcome(name)));
    }

    /** 캐릭터 선택·변경 (SELECT). */
    public RoomResult select(String nickname, String characterName) {
        Optional<Player> requester = find(nickname);
        if (requester.isEmpty()) {
            return RoomResult.reject(RejectCode.NOT_JOINED);
        }
        if (phase == RoomPhase.IN_GAME) {
            return RoomResult.reject(RejectCode.GAME_IN_PROGRESS);
        }
        Optional<Character> character = Character.fromName(characterName);
        if (character.isEmpty()) {
            return RoomResult.reject(RejectCode.CHARACTER_INVALID);
        }
        Player player = requester.get();
        if (player.ready()) {
            return RoomResult.reject(RejectCode.ALREADY_READY);
        }
        if (isTakenByOther(character.get(), player)) {
            return RoomResult.reject(RejectCode.CHARACTER_TAKEN);
        }
        if (player.character() == character.get()) {
            return RoomResult.Accepted.unchanged();
        }

        player.setCharacter(character.get());
        return changed(List.of());
    }

    /** 준비 완료 (READY). */
    public RoomResult ready(String nickname) {
        return setReady(nickname, true);
    }

    /** 준비 취소 (UNREADY). */
    public RoomResult unready(String nickname) {
        return setReady(nickname, false);
    }

    /** 나가기 (LEAVE 또는 연결 끊김). 방에 없는 닉네임이면 아무 일도 하지 않는다. */
    public RoomResult leave(String nickname) {
        Optional<Player> leaving = find(nickname);
        if (leaving.isEmpty()) {
            return RoomResult.Accepted.unchanged();
        }

        players.remove(leaving.get());
        for (int i = 0; i < players.size(); i++) {
            players.get(i).setJoinOrder(i + 1);
        }
        if (players.isEmpty()) {
            phase = RoomPhase.WAITING;
        }
        return changed(List.of());
    }

    private RoomResult setReady(String nickname, boolean ready) {
        Optional<Player> requester = find(nickname);
        if (requester.isEmpty()) {
            return RoomResult.reject(RejectCode.NOT_JOINED);
        }
        if (phase == RoomPhase.IN_GAME) {
            return RoomResult.reject(RejectCode.GAME_IN_PROGRESS);
        }
        Player player = requester.get();
        if (ready && player.character() == null) {
            return RoomResult.reject(RejectCode.NO_CHARACTER);
        }
        if (player.ready() == ready) {
            return RoomResult.Accepted.unchanged();
        }

        player.setReady(ready);
        return changed(List.of());
    }

    /** 상태가 바뀐 뒤 시작 조건을 검사하고, 모두에게 보낼 메시지를 만든다. */
    private RoomResult.Accepted changed(List<Message> toRequester) {
        boolean started = startIfAllReady();
        List<Message> toAll = new ArrayList<>();
        toAll.add(snapshot());
        if (started) {
            toAll.add(Message.gameStart(players()));
        }
        return new RoomResult.Accepted(toRequester, toAll);
    }

    /** 대기 중이고 1명 이상이 모두 준비 완료했으면 게임을 시작한다. */
    private boolean startIfAllReady() {
        if (phase != RoomPhase.WAITING || players.isEmpty()) {
            return false;
        }
        for (Player player : players) {
            if (!player.ready()) {
                return false;
            }
        }
        phase = RoomPhase.IN_GAME;
        return true;
    }

    private boolean isTakenByOther(Character character, Player self) {
        for (Player player : players) {
            if (player != self && player.character() == character) {
                return true;
            }
        }
        return false;
    }

    private Optional<Player> find(String nickname) {
        if (nickname == null) {
            return Optional.empty();
        }
        for (Player player : players) {
            if (player.nickname().equals(nickname)) {
                return Optional.of(player);
            }
        }
        return Optional.empty();
    }
}
