package chiikawa.client;

import chiikawa.common.model.RunPhase;
import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.TeamVoteKind;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RunEntries;
import chiikawa.common.protocol.ResultStats;
import chiikawa.common.protocol.RunEntries.ChoiceKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.MapEdge;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.common.protocol.RunEntries.PartyMember;
import chiikawa.common.protocol.RunEntries.Vote;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * 서버에서 받은 판 상태(지도, 단계, 위치, 투표, 선택지, 판 기록)를 화면과 독립적으로 보관한다 (004 data-model 7번).
 * 투표 결과나 갈 수 있는 칸을 계산하지 않고 받은 값만 둔다. 콘솔과 창이 함께 쓴다.
 * RoomView·BattleView처럼 수신 스레드와 화면 사이의 접근을 동기화한다.
 */
public final class RunView {
    private static final int MAX_LOGS = 10;

    private final LongSupplier nanoTime;
    private List<MapNode> nodes = List.of();
    private List<MapEdge> edges = List.of();
    private RunPhase phase;
    private int floor;
    private String node = Message.START;
    private List<String> path = List.of();
    private List<String> options = List.of();
    private List<Vote> votes = List.of();
    private List<String> waiting = List.of();
    /** 013: 서버가 보낸 동료 HP. 항목이 없으면(투표 밖·예전 서버) null(모름)이다. */
    private List<PartyMember> party;
    private TeamOffer relic;
    private TeamOffer shopRelic;
    private boolean shopRefreshed;
    private TeamVoteKind teamVoteKind = TeamVoteKind.MERCHANT;
    private int totalRounds;
    private ResultStats stats;
    private ChoiceKind choiceKind;
    private List<ChoiceOption> choices = List.of();
    /** 014: 상점 후보 가격(후보 순서). 상점이 아니면 비어 있다. */
    private List<Integer> prices = List.of();
    /** 014/018: 마지막 상점 CHOICES 또는 개인 DECK의 내 잔액. 받은 적이 없으면 null. */
    private Integer gold;
    private List<HandCard> deck = List.of();
    private final Deque<Message> logs = new ArrayDeque<>();
    private long receivedAtNanos;
    private long receivedTimeLeftMs;

    public RunView() {
        this(System::nanoTime);
    }

    /** 시험에서는 잠들지 않고 시간 경과를 확인할 수 있다. */
    RunView(LongSupplier nanoTime) {
        this.nanoTime = Objects.requireNonNull(nanoTime);
    }

    public synchronized void accept(Message message) {
        switch (message.type()) {
            case RUN_MAP -> {
                List<MapNode> nextNodes = MapNode.decodeList(required(message, Message.NODES));
                edges = MapEdge.decodeList(required(message, Message.EDGES));
                nodes = nextNodes;
            }
            case RUN_STATE -> acceptState(message);
            case RUN_STATS -> stats = ResultStats.fromMessage(message);
            case DECK -> {
                List<HandCard> nextDeck = HandCard.decodeList(required(message, Message.CARDS));
                // 018: 개인 DECK의 잔액은 서버 값 그대로 둔다. 항목이 없으면(예전 서버) 기존 값을 유지한다.
                Integer nextGold = message.field(Message.GOLD).map(Integer::parseInt).orElse(null);
                if (nextGold != null && nextGold < 0) throw new IllegalArgumentException("골드가 올바르지 않습니다");
                deck = nextDeck;
                if (nextGold != null) gold = nextGold;
            }
            case CHOICES -> {
                ChoiceKind nextKind = ChoiceKind.valueOf(required(message, Message.KIND));
                List<ChoiceOption> nextChoices = ChoiceOption.decodeList(required(message, Message.OPTIONS));
                List<Integer> nextPrices = List.of();
                Integer nextGold = null;
                if (nextKind == ChoiceKind.SHOP) {
                    // 014: 가격과 잔액은 서버 값 그대로 둔다. 계산하지 않는다.
                    nextPrices = RunEntries.decodePrices(required(message, Message.PRICES));
                    nextGold = Integer.parseInt(required(message, Message.GOLD));
                    if (nextPrices.size() != nextChoices.size() || nextGold < 0) {
                        throw new IllegalArgumentException("상점 값이 올바르지 않습니다");
                    }
                }
                TeamOffer sale = message.field(Message.RELIC).map(TeamOffer::valueOf).orElse(null);
                if (sale != null && !sale.isRelic()) throw new IllegalArgumentException("팀 유물이 아닙니다");
                shopRelic = sale;
                shopRefreshed = message.field(Message.REFRESHED).map(Boolean::parseBoolean).orElse(false);
                choices = nextChoices;
                prices = nextPrices;
                if (nextGold != null) gold = nextGold;
                choiceKind = nextKind;
            }
            case RUN_LOG -> {
                RunEntries.LogEvent event = RunEntries.LogEvent.valueOf(required(message, Message.EVENT));
                String target = required(message, Message.TARGET);
                required(message, Message.VALUE);
                if (event == RunEntries.LogEvent.MOVE) {
                    // 규약 순서상 새 칸의 BATTLE_STATE가 RUN_STATE보다 먼저 온다. 이동 기록의 칸을 지금 위치로 둔다.
                    floor = RunEntries.floorOf(target);
                    node = target;
                    clearChoices();
                }
                logs.addLast(message);
                if (logs.size() > MAX_LOGS) {
                    logs.removeFirst();
                }
            }
            default -> { /* 판 상태와 관계없는 메시지 */ }
        }
    }

    private void clearChoices() {
        shopRelic = null;
        shopRefreshed = false;
        choiceKind = null;
        choices = List.of();
        prices = List.of();
    }

    private void acceptState(Message message) {
        // 모든 항목을 읽은 뒤 함께 바꾼다. 잘못된 메시지가 기존 상태를 일부만 바꾸면 안 된다.
        RunPhase nextPhase = RunPhase.valueOf(required(message, Message.PHASE));
        int nextFloor = Integer.parseInt(required(message, Message.FLOOR));
        String nextNode = required(message, Message.NODE);
        List<String> nextPath = RunEntries.decodeIds(required(message, Message.PATH));
        List<String> nextOptions = RunEntries.decodeIds(required(message, Message.OPTIONS));
        List<Vote> nextVotes = Vote.decodeList(required(message, Message.VOTES));
        List<String> nextWaiting = RunEntries.decodeIds(required(message, Message.WAITING));
        long nextTimeLeftMs = Long.parseLong(required(message, Message.TIME_LEFT_MS));
        int nextTotalRounds = Integer.parseInt(required(message, Message.TOTAL_ROUNDS));
        List<PartyMember> nextParty = message.field(Message.PARTY).map(PartyMember::decodeList).orElse(null);
        TeamOffer nextRelic = message.field(Message.RELIC).map(TeamOffer::valueOf).orElse(null);
        TeamVoteKind nextVoteKind = nextPhase == RunPhase.EVENT
                ? mapNode(nextNode).map(entry -> TeamVoteKind.at(entry.kind())).orElse(TeamVoteKind.MERCHANT)
                : teamVoteKind;
        if (nextRelic != null && !nextRelic.isRelic()) throw new IllegalArgumentException("팀 유물이 아닙니다");
        if (nextFloor < 0 || nextTimeLeftMs < 0 || nextTotalRounds < 0) {
            throw new IllegalArgumentException("판 상태 값이 올바르지 않습니다");
        }
        if (nextPhase != phase) {
            // 선택지는 그 단계에서만 쓴다. 새 단계의 선택지는 이 상태 뒤에 따로 온다.
            clearChoices();
        }
        phase = nextPhase;
        floor = nextFloor;
        node = nextNode;
        path = nextPath;
        options = nextOptions;
        votes = nextVotes;
        waiting = nextWaiting;
        totalRounds = nextTotalRounds;
        party = nextParty;
        relic = nextRelic;
        teamVoteKind = nextVoteKind;
        receivedTimeLeftMs = nextTimeLeftMs;
        receivedAtNanos = nanoTime.getAsLong();
    }

    /** 첫 RUN_STATE를 받기 전에는 빈 값이다. */
    public synchronized Optional<RunPhase> phase() { return Optional.ofNullable(phase); }
    public synchronized List<MapNode> nodes() { return nodes; }
    public synchronized List<MapEdge> edges() { return edges; }
    public synchronized int floor() { return floor; }
    /** 지금 칸 번호. 시작 전이면 {@code START}. */
    public synchronized String node() { return node; }
    public synchronized List<String> path() { return path; }
    public synchronized List<String> options() { return options; }
    public synchronized List<Vote> votes() { return votes; }
    public synchronized List<String> waiting() { return waiting; }
    public synchronized int totalRounds() { return totalRounds; }
    /** 마지막 RUN_STATE의 동료 HP(들어온 순서). 투표와 상점에서 오며, 항목이 없었으면(다른 단계·예전 서버) 빈 값이다. 계산해서 채우지 않는다. */
    public synchronized Optional<List<PartyMember>> party() { return Optional.ofNullable(party); }
    public synchronized Optional<TeamOffer> shopRelic() { return Optional.ofNullable(shopRelic); }
    public synchronized boolean shopRefreshed() { return shopRefreshed; }
    public synchronized Optional<TeamOffer> relic() { return Optional.ofNullable(relic); }
    public synchronized TeamVoteKind teamVoteKind() { return teamVoteKind; }
    public synchronized Optional<ResultStats> stats() { return Optional.ofNullable(stats); }
    public synchronized Optional<ChoiceKind> choiceKind() { return Optional.ofNullable(choiceKind); }
    public synchronized List<ChoiceOption> choices() { return choices; }
    /** 014: 상점 후보의 가격. 상점이 아니면 빈 값. */
    public synchronized Optional<Integer> priceOf(String optionId) {
        for (int i = 0; i < choices.size() && i < prices.size(); i++) {
            if (choices.get(i).id().equals(optionId)) return Optional.of(prices.get(i));
        }
        return Optional.empty();
    }
    /** 014: 서버가 상점에서 알려 준 내 잔액. */
    public synchronized Optional<Integer> gold() { return Optional.ofNullable(gold); }
    public synchronized List<HandCard> deck() { return deck; }
    public synchronized List<Message> logs() { return List.copyOf(logs); }

    /** 판이 끝났는지 (최종 승리 또는 패배). */
    public synchronized boolean isOver() {
        return phase != null && phase.isOver();
    }

    public synchronized Optional<MapNode> mapNode(String id) {
        return nodes.stream().filter(entry -> entry.id().equals(id)).findFirst();
    }

    /** 이 사람이 투표한 칸. */
    public synchronized Optional<String> voteOf(String nickname) {
        return votes.stream().filter(vote -> vote.nickname().equals(nickname)).map(Vote::node).findFirst();
    }

    public synchronized long timeLeftMs() {
        if (receivedTimeLeftMs == 0) {
            return 0;
        }
        long elapsedMs = Math.max(0, TimeUnit.NANOSECONDS.toMillis(nanoTime.getAsLong() - receivedAtNanos));
        return Math.max(0, receivedTimeLeftMs - elapsedMs);
    }

    private static String required(Message message, String key) {
        return message.field(key).orElseThrow(() -> new IllegalArgumentException("필수 항목이 없습니다: " + key));
    }
}
