package chiikawa.server.battle;

import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.Protocol;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * 전투 규칙. 소켓·스레드·시간을 모르는 순수 로직이며, 게임 스레드(GameLoop)에서만 호출한다.
 * 상태 전이와 요청별 검사 순서는 specs/002-ts-turn-battle/data-model.md를 그대로 따른다.
 * 무작위는 생성자로 받은 random만 쓴다.
 */
public final class Battle {

    /** 시작 전이거나 끝나서 아무도 행동하지 않는 상태. */
    private static final int NO_TURN = -2;
    private static final int MONSTER_TURN = -1;

    private final List<BattlePlayer> players;
    private final Monster monster;
    private final Random random;
    private int round;
    /** 지금 차례인 플레이어의 인덱스, 또는 MONSTER_TURN, NO_TURN. */
    private int turn = NO_TURN;
    private long turnSeq;
    private BattleOutcome result = BattleOutcome.ONGOING;
    private int nextCardId = 1;

    /**
     * @param roomPlayers 방 플레이어 (들어온 순서, 1~3명, 모두 캐릭터를 고른 상태)
     * @param random      덱 섞기와 몬스터 대상 고르기에 쓴다
     */
    public Battle(List<PlayerEntry> roomPlayers, Random random) {
        if (roomPlayers.isEmpty() || roomPlayers.size() > Protocol.MAX_PLAYERS) {
            throw new IllegalArgumentException("인원이 올바르지 않습니다: " + roomPlayers.size());
        }
        for (PlayerEntry entry : roomPlayers) {
            if (entry.character() == null) {
                throw new IllegalArgumentException("캐릭터를 고르지 않았습니다: " + entry.nickname());
            }
        }
        this.players = roomPlayers.stream()
                .map(entry -> new BattlePlayer(entry.nickname(), entry.character()))
                .toList();
        this.monster = Monster.forPlayers(players.size());
        this.random = random;
    }

    /** 지금 차례인 플레이어의 닉네임. 몬스터 차례이거나 시작 전·끝난 뒤면 빈 값. */
    public Optional<String> currentTurn() {
        return isPlayerTurn() ? Optional.of(players.get(turn).nickname()) : Optional.empty();
    }

    /** 차례가 바뀔 때마다 1 늘어나는 번호. 지난 턴의 시간 초과를 가려낼 때 쓴다. */
    public long turnSeq() {
        return turnSeq;
    }

    /** @param timeLeftMs 플레이어 차례의 남은 시간. 플레이어 차례가 아니면 무시하고 0을 보낸다 */
    public Message snapshot(long timeLeftMs) {
        return Message.battleState(round, turnKey(), isPlayerTurn() ? timeLeftMs : 0, result.name(),
                monster.toEntry(), players.stream().map(BattlePlayer::toEntry).toList());
    }

    /** 전투 시작. T026에서 채운다. */
    public BattleResult start() {
        throw new UnsupportedOperationException("T026");
    }

    /** @param target 대상. 생략했으면 null. T036에서 채운다. */
    public BattleResult play(String nickname, String cardId, String target) {
        throw new UnsupportedOperationException("T036");
    }

    /** 턴 종료. T026에서 채운다. */
    public BattleResult endTurn(String nickname) {
        throw new UnsupportedOperationException("T026");
    }

    /** 시간 초과. 지난 턴의 것이면 무시한다. T027에서 채운다. */
    public BattleResult timeout(long turnSeq) {
        throw new UnsupportedOperationException("T027");
    }

    /** 연결 끊김 또는 나가기. T042에서 채운다. */
    public BattleResult leave(String nickname) {
        throw new UnsupportedOperationException("T042");
    }

    private boolean isPlayerTurn() {
        return turn >= 0;
    }

    private String turnKey() {
        return switch (turn) {
            case NO_TURN -> "";
            case MONSTER_TURN -> BattleEntries.MONSTER_TARGET;
            default -> players.get(turn).nickname();
        };
    }
}
