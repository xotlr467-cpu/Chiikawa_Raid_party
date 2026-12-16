package chiikawa.server.room;

import chiikawa.common.model.Character;
import chiikawa.common.model.Difficulty;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import chiikawa.common.protocol.RejectCode;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/**
 * 하나뿐인 방의 규칙. 소켓과 스레드를 모르는 순수 로직이며, 게임 스레드(GameLoop)에서만 호출한다.
 * 요청별 검사 순서와 거절 코드는 specs/001-ts-room-lobby/data-model.md를 그대로 따른다.
 * 012부터 준비만으로는 시작하지 않고, 방장(들어온 순서의 첫 사람)의 START로만 시작한다.
 *
 * <p>요청자 닉네임이 null이면 아직 입장하지 않은 연결이라는 뜻이다.
 */
public final class Room {

    private RoomPhase phase = RoomPhase.WAITING;
    private final List<Player> players = new ArrayList<>();
    private Difficulty difficulty = Difficulty.DEFAULT;

    public RoomPhase phase() {
        return phase;
    }

    /** 끝난 판에서 로비로 돌아간다. 준비는 모두 풀고, 방장은 들어온 순서 그대로 첫 사람이다. */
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

    /** 방장 닉네임. 들어온 순서의 첫 사람이며, 방장이 나가면 다음 사람이 물려받는다. 빈 방이면 빈 값. */
    public Optional<String> leader() {
        return players.isEmpty() ? Optional.empty() : Optional.of(players.get(0).nickname());
    }

    /** 현재 방 상태를 담은 ROOM_STATE 메시지. 난이도가 보통이면 기존 형식 그대로이다 (019). */
    public Message snapshot() {
        return Message.roomState(phase.name(), players(), leader().orElse(""), difficulty);
    }

    /** 019: 방장이 고른 난이도. 처음은 보통이고, 다시 하기로 로비에 돌아와도 유지한다. */
    public Difficulty difficulty() {
        return difficulty;
    }

    /**
     * 019 난이도 변경 (DIFFICULTY). 대기 중인 로비에서 방장만 바꿀 수 있다. 같은 값이면 변화 없음.
     * 준비 상태는 그대로 둔다.
     */
    public RoomResult setDifficulty(String nickname, String difficultyName) {
        Optional<Player> requester = find(nickname);
        if (requester.isEmpty()) {
            return RoomResult.reject(RejectCode.NOT_JOINED);
        }
        if (phase != RoomPhase.WAITING) {
            return RoomResult.reject(RejectCode.GAME_IN_PROGRESS);
        }
        if (requester.get() != players.get(0)) {
            return RoomResult.reject(RejectCode.NOT_LEADER);
        }
        Optional<Difficulty> next = Difficulty.fromName(difficultyName);
        if (next.isEmpty()) {
            return RoomResult.reject(RejectCode.DIFFICULTY_INVALID);
        }
        if (next.get() == difficulty) {
            return RoomResult.Accepted.unchanged();
        }
        difficulty = next.get();
        return changed(List.of());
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

    /**
     * 게임 시작 (START). 대기 중에 방장이 보냈고, 지금 방에 있는 1~3명 모두가 서로 다른 캐릭터를 고르고
     * 준비했을 때만 시작한다. 이미 시작한 뒤의 START(중복 포함)는 GAME_IN_PROGRESS로 거절한다.
     */
    public RoomResult start(String nickname) {
        Optional<Player> requester = find(nickname);
        if (requester.isEmpty()) {
            return RoomResult.reject(RejectCode.NOT_JOINED);
        }
        if (phase != RoomPhase.WAITING) {
            return RoomResult.reject(RejectCode.GAME_IN_PROGRESS);
        }
        if (requester.get() != players.get(0)) {
            return RoomResult.reject(RejectCode.NOT_LEADER);
        }
        if (!canStart()) {
            return RoomResult.reject(RejectCode.NOT_ALL_READY);
        }
        phase = RoomPhase.IN_GAME;
        return new RoomResult.Accepted(List.of(), List.of(snapshot(), Message.gameStart(players())));
    }

    /** 지금 방의 1~3명 모두가 캐릭터를 고르고 준비했고 캐릭터가 겹치지 않는지. */
    private boolean canStart() {
        if (players.isEmpty() || players.size() > Protocol.MAX_PLAYERS) {
            return false;
        }
        EnumSet<Character> picked = EnumSet.noneOf(Character.class);
        for (Player player : players) {
            if (!player.ready() || player.character() == null || !picked.add(player.character())) {
                return false;
            }
        }
        return true;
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
            difficulty = Difficulty.DEFAULT;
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

    /** 상태가 바뀐 뒤 모두에게 보낼 방 상태를 만든다. 준비만으로는 시작하지 않는다 (012). */
    private RoomResult.Accepted changed(List<Message> toRequester) {
        return new RoomResult.Accepted(toRequester, List.of(snapshot()));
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
