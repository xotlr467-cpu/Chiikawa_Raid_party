package chiikawa.server.run;

import chiikawa.common.protocol.ShopActions;
import static chiikawa.server.run.RunResult.Outgoing.all;
import static chiikawa.server.run.RunResult.Outgoing.to;

import chiikawa.common.model.Difficulty;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.model.TeamOffer;
import chiikawa.common.model.TeamVoteKind;
import chiikawa.common.protocol.BattleEntries.HandCard;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.RunEntries;
import chiikawa.common.protocol.RunEntries.ChoiceKind;
import chiikawa.common.protocol.RunEntries.ChoiceOption;
import chiikawa.common.protocol.RunEntries.LogEvent;
import chiikawa.common.protocol.RunEntries.MapNode;
import chiikawa.common.protocol.RunEntries.MemberState;
import chiikawa.common.protocol.RunEntries.PartyMember;
import chiikawa.common.protocol.RunEntries.Vote;
import chiikawa.server.battle.Battle;
import chiikawa.server.battle.TeamRescue;
import chiikawa.server.battle.BattleOutcome;
import chiikawa.server.battle.BattleResult;
import chiikawa.server.battle.Card;
import chiikawa.server.battle.Seat;
import chiikawa.server.battle.RunStatistics;
import chiikawa.server.run.RunResult.Outgoing;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 한 판의 규칙 (004 data-model 1번): 지도, 투표, 칸 처리(전투·휴식·강화), 전투 이어가기, 보상.
 * 소켓·스레드·시간을 모르는 순수 로직이며 게임 스레드(GameLoop)에서만 부른다.
 * 전투 한 번은 칸에 도착할 때마다 새로 만드는 {@link Battle}이 맡는다.
 */
public final class Run {

    /** 투표 마감. 시간을 재는 일은 GameLoop가 맡는다. */
    public static final long VOTE_LIMIT_MS = 20000;
    /** 보상·강화 선택 마감. */
    public static final long CHOICE_LIMIT_MS = 30000;
    /** 전투 승리 뒤 쓰러져 있던 사람이 살아나는 HP (최대 HP의 %, 내림, 최소 1). */
    static final int REVIVE_PERCENT = 20;
    /** 휴식 칸에서 회복하는 HP (최대 HP의 %, 내림). */
    static final int REST_HEAL_PERCENT = 30;
    static final int MIN_DECK_SIZE = 5;
    /** 중간보스 뒤 팀 유물 투표에 나오는 서로 다른 유물 수. */
    static final int RELIC_OFFER_COUNT = 2;
    /** 부활 방울이 있을 때 부활 HP (최대 HP의 %). */
    static final int BELL_REVIVE_PERCENT = 50;
    /** 약초 주머니: 전투 승리 뒤 회복 (최대 HP의 %). */
    static final int POUCH_HEAL_PERCENT = 10;
    /** 약초 지도: 상인 약초 회복 (최대 HP의 %). */
    static final int HERB_MAP_PERCENT = 30;
    /** 지름길 지도·휴대 텐트: 떠날 때 회복 (최대 HP의 %). */
    static final int LEAVE_HEAL_PERCENT = 15;
    static final int SHIELD_RELIC_AMOUNT = 3;
    static final int BANNER_SHIELD_AMOUNT = 8;
    static final int ACORN_MAX_HP = 10;
    /** 016 수상한 상자 '단숨에 열기'가 실패했을 때 잃는 HP (최대 HP의 %). */
    static final int BOX_DAMAGE_PERCENT = 10;

    private final RunMap map;
    private final Difficulty difficulty;
    private final List<RunPlayer> players;
    private final Random random;
    private final RunStatistics statistics;
    private RunPhase phase = RunPhase.VOTE;
    private TeamOffer relic;
    /** 이번 중간보스 유물 투표에 나온 후보. 유물 투표가 열릴 때 무작위로 정한다. */
    private List<TeamOffer> relicOffers = List.of();
    private String node = Message.START;
    private final List<String> path = new ArrayList<>();
    private List<String> options = List.of();
    private final Map<String, String> votes = new HashMap<>();
    /** 보상·강화 중 사람별 후보. 연결된 사람만 있다. */
    private final Map<String, List<ChoiceOption>> offers = new LinkedHashMap<>();
    private final Set<String> picked = new HashSet<>();
    /** 027: 이번 상점에서 새로고침을 쓴 사람. */
    private final Set<String> refreshed = new HashSet<>();
    /** 027: 이번 상점에서 살 수 있는 팀 유물. 팀에 유물이 있거나 누가 샀으면 null. */
    private TeamOffer shopRelic;
    /** 새로 얻는 카드의 번호. 판 안에서 겹치지 않는다. */
    private int nextCardId;
    private final TeamRescue rescue = new TeamRescue();
    private Battle battle;
    private int finishedRounds;
    /** 마감이 바뀔 때마다 늘어나는 번호의 바탕. 전투 중에는 전투의 차례 번호를 더한다. */
    private long seqBase;
    private boolean started;

    /** @param roomPlayers 방 플레이어 (들어온 순서, 1~3명, 모두 캐릭터를 고른 상태) */
    public Run(List<PlayerEntry> roomPlayers, Random random) {
        this(roomPlayers, random, Difficulty.DEFAULT);
    }

    /** 019: 방장이 고른 난이도로 판을 만든다. 모든 전투의 적 최대 HP에 배율을 건다. */
    public Run(List<PlayerEntry> roomPlayers, Random random, Difficulty difficulty) {
        this(roomPlayers, RunMap.generate(random), random, difficulty);
    }

    /** 시험에서 지도를 정해 둘 때 쓴다. */
    Run(List<PlayerEntry> roomPlayers, RunMap map, Random random) {
        this(roomPlayers, map, random, Difficulty.DEFAULT);
    }

    Run(List<PlayerEntry> roomPlayers, RunMap map, Random random, Difficulty difficulty) {
        this.difficulty = difficulty == null ? Difficulty.DEFAULT : difficulty;
        this.map = map;
        this.random = random;
        List<RunPlayer> created = new ArrayList<>();
        for (Seat seat : Battle.startingSeats(roomPlayers)) {
            created.add(new RunPlayer(seat.nickname(), seat.character(), seat.deck()));
        }
        this.players = List.copyOf(created);
        this.statistics = new RunStatistics(created.stream().map(RunPlayer::nickname).toList());
        this.nextCardId = 1 + created.stream().mapToInt(player -> player.deck().size()).sum();
    }

    /** 019: 이 판의 난이도. */
    public Difficulty difficulty() {
        return difficulty;
    }

    // ---- 요청 ----

    /** 판 시작: RUN_MAP → RUN_STATE(VOTE, 1층). 한 번만 부른다. */
    public RunResult start() {
        if (started) {
            throw new IllegalStateException("이미 시작했습니다");
        }
        started = true;
        List<Outgoing> out = new ArrayList<>();
        out.add(all(map.toMessage()));
        goNext(out);
        return new RunResult.Accepted(out);
    }

    public RunResult vote(String nickname, String nodeId) {
        if (!phase.isVoting()) {
            return new RunResult.Rejected(RejectCode.NOT_VOTING);
        }
        if (!options.contains(nodeId)) {
            return new RunResult.Rejected(phase == RunPhase.EVENT ? RejectCode.OPTION_INVALID : RejectCode.NODE_INVALID);
        }
        Optional<RunPlayer> voter = find(nickname).filter(RunPlayer::connected);
        if (voter.isEmpty()) {
            return new RunResult.Rejected(RejectCode.NOT_JOINED);
        }
        votes.put(nickname, nodeId);
        List<Outgoing> out = new ArrayList<>();
        if (allVoted()) {
            resolveVote(out);
        } else {
            out.add(all(state()));
        }
        return new RunResult.Accepted(out);
    }

    public RunResult play(String nickname, String cardId, String target) {
        return inBattle(() -> battle.play(nickname, cardId, target));
    }

    public RunResult endTurn(String nickname) {
        return inBattle(() -> battle.endTurn(nickname));
    }

    /** 보상·강화 선택. 한 번 고르면 바꿀 수 없고, {@code SKIP}이면 건너뛴다. */
    public RunResult choose(String nickname, String option) {
        if (!choosing()) {
            return new RunResult.Rejected(RejectCode.NOT_CHOOSING);
        }
        Optional<RunPlayer> chooser = find(nickname).filter(RunPlayer::connected);
        if (chooser.isEmpty()) {
            return new RunResult.Rejected(RejectCode.NOT_JOINED);
        }
        if (picked.contains(nickname)) {
            return new RunResult.Rejected(RejectCode.ALREADY_CHOSEN);
        }
        List<Outgoing> out = new ArrayList<>();
        if (phase == RunPhase.SHOP && ShopActions.isAction(option)) {
            Optional<RejectCode> rejected = shopAction(chooser.get(), option, out);
            if (rejected.isPresent()) {
                return new RunResult.Rejected(rejected.get());
            }
            if (ShopActions.REFRESH.equals(option)) {
                // 새로고침은 최종 행동이 아니다. 고른 것으로 치지 않는다.
                return new RunResult.Accepted(out);
            }
        } else if (Message.SKIP.equals(option)) {
            out.add(all(Message.runLog(LogEvent.SKIP, nickname, "")));
        } else {
            Optional<ChoiceOption> chosen = offers.getOrDefault(nickname, List.of()).stream()
                    .filter(candidate -> candidate.id().equals(option)).findFirst();
            if (chosen.isEmpty()) {
                return new RunResult.Rejected(RejectCode.OPTION_INVALID);
            }
            // 014: 잔액보다 비싼 카드는 거절하고, 다시 고르거나 무료로 지나갈 수 있다.
            if (phase == RunPhase.SHOP && chooser.get().gold() < Shop.price(chosen.get().card())) {
                return new RunResult.Rejected(RejectCode.NOT_ENOUGH_GOLD);
            }
            apply(phase, chooser.get(), chosen.get(), out);
        }
        picked.add(nickname);
        if (allPicked()) {
            finishChoice(out);
        } else {
            out.add(all(state()));
        }
        return new RunResult.Accepted(out);
    }

    /** 마감. 지금 마감의 번호가 아니면(늦게 온 시간 초과) 무시한다. */
    public RunResult timeout(long seq) {
        if (seq != timerSeq()) {
            return RunResult.Accepted.unchanged();
        }
        List<Outgoing> out = new ArrayList<>();
        switch (phase) {
            case VOTE, EVENT -> resolveVote(out);
            case BATTLE -> afterBattleAction(battle.timeout(battle.turnSeq()), out);
            case REWARD, UPGRADE, REMOVE, SHOP -> {
                // 마감까지 안 고른 사람은 건너뛴 것으로 한다(FR-019).
                for (RunPlayer player : players) {
                    if (player.connected() && !picked.contains(player.nickname())) {
                        out.add(all(Message.runLog(LogEvent.SKIP, player.nickname(), "")));
                    }
                }
                finishChoice(out);
            }
            default -> {
            }
        }
        return new RunResult.Accepted(out);
    }

    /** 연결 끊김 또는 나가기. 끊긴 사람은 돌아오지 않고, 표는 버리고, 다음 전투에서도 LEFT이다. */
    public RunResult leave(String nickname) {
        Optional<RunPlayer> leaving = find(nickname).filter(RunPlayer::connected);
        if (leaving.isEmpty() || phase.isOver()) {
            return RunResult.Accepted.unchanged();
        }
        leaving.get().disconnect();
        statistics.leave(nickname);
        votes.remove(nickname);
        if (phase == RunPhase.EVENT) {
            // 남은 팀원 기준으로 선택지를 다시 정하고, 사라진 선택지(예: 무료 통과)에 걸린 표는 버린다.
            options = teamOptions();
            votes.values().removeIf(choice -> !options.contains(choice));
        }
        List<Outgoing> out = new ArrayList<>();
        if (phase == RunPhase.BATTLE) {
            afterBattleAction(battle.leave(nickname), out);
        } else if (players.stream().noneMatch(RunPlayer::connected)) {
            end(RunPhase.DEFEAT, out);
        } else if (phase.isVoting() && allVoted()) {
            resolveVote(out);
        } else if (choosing() && allPicked()) {
            finishChoice(out);
        } else {
            out.add(all(state()));
        }
        return new RunResult.Accepted(out);
    }

    // ---- GameLoop가 읽는 값 ----

    public RunPhase phase() {
        return phase;
    }

    /** 마감이 바뀔 때마다 늘어나는 번호. GameLoop는 바뀌면 타이머를 다시 맞춘다. */
    public long timerSeq() {
        return phase == RunPhase.BATTLE && battle != null ? seqBase + battle.turnSeq() : seqBase;
    }

    /** 지금 마감까지의 시간. 마감이 없으면(몬스터 차례, 끝) 0. */
    public long timerLimitMs() {
        return switch (phase) {
            case VOTE, EVENT -> VOTE_LIMIT_MS;
            case REWARD, UPGRADE, REMOVE, SHOP -> CHOICE_LIMIT_MS;
            case BATTLE -> battle.currentTurn().isPresent() ? Battle.TURN_LIMIT_MS : 0;
            default -> 0;
        };
    }

    /** 재접속한 사람의 현재 상태. 타이머, 투표, 지급된 카드 및 선택 결과를 바꾸지 않는다. */
    public List<Message> reconnectSnapshot(String nickname, long timeLeftMs) {
        var owner = find(nickname).filter(RunPlayer::connected).orElseThrow();
        List<Outgoing> out = new ArrayList<>();
        out.add(to(nickname, map.toMessage()));
        if (phase.isOver()) out.add(to(nickname, statistics.snapshot().toMessage()));
        out.add(to(nickname, snapshot(timeLeftMs)));
        if (phase == RunPhase.BATTLE) {
            out.add(to(nickname, battle.handSnapshot(nickname)));
            out.add(to(nickname, battle.snapshot(timeLeftMs)));
        } else if (choosing() && !picked.contains(nickname)) {
            var candidates = offers.get(nickname);
            out.add(to(nickname, phase == RunPhase.SHOP
                    ? shopSnapshot(nickname).orElseThrow()
                    : Message.choices(ChoiceKind.valueOf(phase.name()), candidates)));
        }
        sendDeck(owner, out);
        return out.stream().map(Outgoing::message).toList();
    }

    /** 지금 판 상태 (RUN_STATE). */
    public Message snapshot(long timeLeftMs) {
        boolean voting = phase.isVoting();
        List<Vote> voteList = new ArrayList<>();
        if (voting) {
            for (RunPlayer player : players) {
                String chosen = votes.get(player.nickname());
                if (chosen != null && player.connected()) {
                    voteList.add(new Vote(player.nickname(), chosen));
                }
            }
        }
        List<String> waiting = new ArrayList<>();
        if (choosing()) {
            for (RunPlayer player : players) {
                if (player.connected() && !picked.contains(player.nickname())) {
                    waiting.add(player.nickname());
                }
            }
        }
        List<String> shownOptions = voting ? options : List.of();
        long shownTimeLeftMs = timerLimitMs() > 0 && phase != RunPhase.BATTLE ? timeLeftMs : 0;
        // 투표와 상점에 현재 동료 HP를 함께 보낸다.
        Message state = voting || phase == RunPhase.SHOP
                ? Message.runState(phase, floor(), node, path, shownOptions, voteList, waiting, shownTimeLeftMs,
                        totalRounds(), party())
                : Message.runState(phase, floor(), node, path, shownOptions, voteList, waiting, shownTimeLeftMs,
                        totalRounds());
        return relic == null ? state : state.withField(Message.RELIC, relic.name());
    }

    /** 013: 들어온 순서의 동료 HP. 투표 단계에서는 전투가 없으므로 판의 값이 지금 값이다. */
    private List<PartyMember> party() {
        List<PartyMember> party = new ArrayList<>();
        for (RunPlayer player : players) {
            MemberState state = !player.connected() ? MemberState.LEFT
                    : player.hp() == 0 ? MemberState.DOWN : MemberState.ACTIVE;
            party.add(new PartyMember(player.nickname(), player.hp(), player.maxHp(), state));
        }
        return party;
    }

    public RunMap map() {
        return map;
    }

    /** 지금 층. 시작 전이면 0. */
    public int floor() {
        return node.equals(Message.START) ? 0 : RunEntries.floorOf(node);
    }

    public int totalRounds() {
        return finishedRounds + (battle != null ? battle.round() : 0);
    }

    /** 시험에서 HP 같은 상황을 만들 때 쓴다. */
    RunPlayer player(String nickname) {
        return find(nickname).orElseThrow();
    }

    /** 014: 이 사람의 골드. 시험과 기록에서 쓴다. */
    public int gold(String nickname) {
        return find(nickname).map(RunPlayer::gold).orElse(0);
    }

    /** 시험에서 지금 전투를 볼 때 쓴다. */
    Battle battle() {
        return battle;
    }

    /** 시험에서 열린 유물 투표의 후보를 정해 둘 때 쓴다. */
    void offerRelicsForTest(TeamOffer first, TeamOffer second) {
        if (phase != RunPhase.EVENT || TeamVoteKind.at(map.node(node).kind()) != TeamVoteKind.RELIC
                || !first.isRelic() || !second.isRelic() || first == second) {
            throw new IllegalStateException("유물 투표 중이 아닙니다");
        }
        relicOffers = List.of(first, second);
        options = teamOptions();
        votes.clear();
    }

    // ---- 진행 ----

    private RunResult inBattle(Supplier<BattleResult> action) {
        if (phase != RunPhase.BATTLE) {
            return new RunResult.Rejected(RejectCode.NOT_IN_BATTLE);
        }
        BattleResult result = action.get();
        if (result instanceof BattleResult.Rejected rejected) {
            return new RunResult.Rejected(rejected.code());
        }
        List<Outgoing> out = new ArrayList<>();
        afterBattleAction(result, out);
        return new RunResult.Accepted(out);
    }

    /** 002 순서(BATTLE_LOG → HAND → BATTLE_STATE·BATTLE_END)로 담고, 전투가 끝났으면 판을 잇는다. */
    private void afterBattleAction(BattleResult result, List<Outgoing> out) {
        if (!(result instanceof BattleResult.Accepted accepted)) {
            return;
        }
        accepted.logs().forEach(message -> out.add(all(message)));
        accepted.hands().forEach((nickname, message) -> out.add(to(nickname, message)));
        accepted.toAll().forEach(message -> out.add(all(message)));
        if (battle.outcome() != BattleOutcome.ONGOING) {
            finishBattle(out);
        }
    }

    private void finishBattle(List<Outgoing> out) {
        for (Seat seat : battle.seats()) {
            RunPlayer player = player(seat.nickname());
            player.setHp(seat.hp());
            if (!seat.connected()) {
                player.disconnect();
            }
        }
        BattleOutcome outcome = battle.outcome();
        seqBase = timerSeq() + 1;
        finishedRounds += battle.round();
        battle = null;
        if (outcome == BattleOutcome.DEFEAT) {
            end(RunPhase.DEFEAT, out);
        } else if (map.node(node).kind() == NodeKind.FINAL_BOSS) {
            end(RunPhase.VICTORY, out);
        } else {
            startReward(out);
        }
    }

    /** FR-016: 연결된 사람 중 쓰러진 사람을 살리고, 사람마다 보상 후보를 보낸다. */
    private void startReward(List<Outgoing> out) {
        // 약초 주머니는 싸움을 버틴 사람만 회복한다. 부활보다 먼저 처리한다.
        if (relic == TeamOffer.RELIC_HERB_POUCH) healLiving(POUCH_HEAL_PERCENT, out);
        int revivePercent = relic == TeamOffer.RELIC_BELL ? BELL_REVIVE_PERCENT : REVIVE_PERCENT;
        for (RunPlayer player : players) {
            if (player.connected() && player.hp() == 0) {
                int hp = Math.max(1, player.maxHp() * revivePercent / 100);
                player.setHp(hp);
                out.add(all(Message.runLog(LogEvent.REVIVE, player.nickname(), String.valueOf(hp))));
            }
        }
        // 014: 승리 골드는 연결된 사람마다 개인 잔액에 쌓는다.
        int gold = Shop.goldFor(map.node(node).kind());
        if (gold > 0) {
            for (RunPlayer player : players) {
                if (player.connected()) {
                    player.addGold(gold);
                    out.add(all(Message.runLog(LogEvent.GOLD, player.nickname(), String.valueOf(gold))));
                }
            }
        }
        boolean midBoss = map.node(node).kind() == NodeKind.MID_BOSS;
        openChoice(RunPhase.REWARD, out, player -> Rewards.offer(player.character(), midBoss, random));
    }

    /** 선택 단계를 연다: RUN_STATE(모두) → CHOICES(사람마다). */
    private void openChoice(RunPhase kind, List<Outgoing> out, Function<RunPlayer, List<ChoiceOption>> offerer) {
        seqBase = timerSeq() + 1;
        phase = kind;
        offers.clear();
        picked.clear();
        refreshed.clear();
        shopRelic = null;
        if (kind == RunPhase.SHOP && relic == null) {
            var pool = TeamOffer.relics();
            shopRelic = pool.get(random.nextInt(pool.size()));
        }
        for (RunPlayer player : players) {
            if (player.connected()) {
                offers.put(player.nickname(), offerer.apply(player));
            }
        }
        out.add(all(state()));
        ChoiceKind choiceKind = ChoiceKind.valueOf(kind.name());
        offers.forEach((nickname, candidates) -> {
            out.add(to(nickname, kind == RunPhase.SHOP
                    ? shopChoices(nickname)
                    : Message.choices(choiceKind, candidates)));
            sendDeck(player(nickname), out);
        });
    }

    private Message shopChoices(String nickname) {
        List<ChoiceOption> candidates = offers.getOrDefault(nickname, List.of());
        Message choices = Message.shopChoices(candidates, Shop.prices(candidates), player(nickname).gold(), shopRelic);
        return refreshed.contains(nickname) ? choices.withField(Message.REFRESHED, "true") : choices;
    }

    /**
     * 027 상점 특수 행동. 받아들이면 결제·효과·기록을 out에 담고 빈 값을, 아니면 거절 코드를 돌려준다.
     * 새로고침 외에는 최종 행동이며 부른 쪽이 고른 것으로 처리한다. 게임 스레드에서만 부르므로
     * 유물 동시 구매는 먼저 처리된 사람만 성공하고 뒤 사람은 {@link RejectCode#RELIC_OWNED}를 받는다.
     */
    private Optional<RejectCode> shopAction(RunPlayer player, String option, List<Outgoing> out) {
        String nickname = player.nickname();
        if (ShopActions.REFRESH.equals(option)) {
            if (refreshed.contains(nickname)) return Optional.of(RejectCode.REFRESH_UNAVAILABLE);
            if (player.gold() < ShopActions.REFRESH_PRICE) return Optional.of(RejectCode.NOT_ENOUGH_GOLD);
            player.spendGold(ShopActions.REFRESH_PRICE);
            refreshed.add(nickname);
            offers.put(nickname, Rewards.refresh(player.character(), offers.get(nickname), random));
            out.add(all(Message.runLog(LogEvent.SHOP_SERVICE, nickname, "REFRESH:" + ShopActions.REFRESH_PRICE)));
            out.add(to(nickname, shopChoices(nickname)));
            sendDeck(player, out);
            return Optional.empty();
        }
        if (ShopActions.HEAL.equals(option)) {
            if (player.hp() == 0 || player.hp() >= player.maxHp()) return Optional.of(RejectCode.OPTION_INVALID);
            if (player.gold() < ShopActions.HEAL_PRICE) return Optional.of(RejectCode.NOT_ENOUGH_GOLD);
            player.spendGold(ShopActions.HEAL_PRICE);
            out.add(all(Message.runLog(LogEvent.SHOP_SERVICE, nickname, "HEAL:" + ShopActions.HEAL_PRICE)));
            heal(player, Math.max(1, player.maxHp() * ShopActions.HEAL_PERCENT / 100), out);
            sendDeck(player, out);
            return Optional.empty();
        }
        if (ShopActions.RELIC.equals(option)) {
            if (relic != null) return Optional.of(RejectCode.RELIC_OWNED);
            if (shopRelic == null) return Optional.of(RejectCode.OPTION_INVALID);
            if (player.gold() < ShopActions.RELIC_PRICE) return Optional.of(RejectCode.NOT_ENOUGH_GOLD);
            TeamOffer bought = shopRelic;
            player.spendGold(ShopActions.RELIC_PRICE);
            shopRelic = null;
            out.add(all(Message.runLog(LogEvent.SHOP_SERVICE, nickname, bought.name() + ":" + ShopActions.RELIC_PRICE)));
            gainRelic(bought, out);
            sendDeck(player, out);
            // 아직 고르는 다른 사람의 상점에서 유물을 내린다.
            for (String other : offers.keySet()) {
                if (!other.equals(nickname) && !picked.contains(other) && find(other).map(RunPlayer::connected).orElse(false)) {
                    out.add(to(other, shopChoices(other)));
                }
            }
            return Optional.empty();
        }
        Optional<String> target = ShopActions.removeTarget(option);
        if (target.isPresent()) {
            Optional<Card> card = player.deck().stream().filter(entry -> entry.id().equals(target.get())).findFirst();
            if (card.isEmpty() || player.deck().size() <= ShopActions.MIN_DECK_SIZE) {
                return Optional.of(RejectCode.OPTION_INVALID);
            }
            if (player.gold() < ShopActions.REMOVE_PRICE) return Optional.of(RejectCode.NOT_ENOUGH_GOLD);
            player.spendGold(ShopActions.REMOVE_PRICE);
            player.removeCard(card.get().id());
            out.add(all(Message.runLog(LogEvent.SHOP_SERVICE, nickname, "REMOVE:" + ShopActions.REMOVE_PRICE)));
            out.add(all(Message.runLog(LogEvent.REMOVE, nickname, card.get().card().key())));
            sendDeck(player, out);
            return Optional.empty();
        }
        return Optional.of(RejectCode.OPTION_INVALID);
    }

    /** 027 재접속용: 이 사람의 지금 상점 CHOICES. 상점이 아니거나 이미 골랐으면 빈 값. */
    public Optional<Message> shopSnapshot(String nickname) {
        if (phase != RunPhase.SHOP || picked.contains(nickname) || !offers.containsKey(nickname)) {
            return Optional.empty();
        }
        return Optional.of(shopChoices(nickname));
    }

    private static void sendDeck(RunPlayer player, List<Outgoing> out) {
        var cards = player.deck().stream().map(card -> new HandCard(card.id(), card.card())).toList();
        out.add(to(player.nickname(), Message.deck(cards, player.gold())));
    }

    /** FR-021: 연결된 사람 모두 최대 HP의 30%(내림)만큼 회복하고 기다리지 않고 다음으로 간다. */
    private void rest(List<Outgoing> out) {
        int percent = relic == TeamOffer.RELIC_REST ? 40 : REST_HEAL_PERCENT;
        for (RunPlayer player : players) {
            if (player.connected()) {
                int before = player.hp();
                player.setHp(before + player.maxHp() * percent / 100);
                out.add(all(Message.runLog(LogEvent.HEAL, player.nickname(), String.valueOf(player.hp() - before))));
            }
        }
        goNext(out);
    }

    /** 강화 후보: 내 덱에서 아직 v3에 도달하지 않은 카드. */
    private static List<ChoiceOption> upgradable(RunPlayer player) {
        return player.deck().stream().filter(card -> card.card().canUpgrade())
                .map(card -> new ChoiceOption(card.id(), card.card())).toList();
    }

    private static List<ChoiceOption> removable(RunPlayer player) {
        return player.deck().stream().map(card -> new ChoiceOption(card.id(), card.card())).toList();
    }

    /** 고른 것을 바로 덱에 반영하고 모두에게 알린다. 보상은 새 카드, 강화는 같은 번호의 카드를 바꾼다. */
    private void apply(RunPhase phase, RunPlayer player, ChoiceOption chosen, List<Outgoing> out) {
        if (phase == RunPhase.REMOVE) {
            player.removeCard(chosen.id());
            out.add(all(Message.runLog(LogEvent.REMOVE, player.nickname(), chosen.card().key())));
            sendDeck(player, out);
            return;
        }
        if (phase == RunPhase.UPGRADE) {
            Card card = new Card(chosen.id(), chosen.card().upgrade());
            player.replaceCard(card);
            out.add(all(Message.runLog(LogEvent.UPGRADE, player.nickname(), card.card().key())));
            sendDeck(player, out);
            return;
        }
        Card card = new Card("c" + nextCardId, chosen.card());
        nextCardId += 1;
        player.addCard(card);
        if (phase == RunPhase.SHOP) {
            int price = Shop.price(chosen.card());
            player.spendGold(price);
            out.add(all(Message.runLog(LogEvent.BUY, player.nickname(), card.card().key() + ":" + price)));
        } else {
            out.add(all(Message.runLog(LogEvent.GAIN, player.nickname(), card.card().key())));
        }
        sendDeck(player, out);
    }

    private void finishChoice(List<Outgoing> out) {
        offers.clear();
        picked.clear();
        if (phase == RunPhase.REWARD && map.node(node).kind() == NodeKind.MID_BOSS && relic == null) {
            openTeamVote(out);
        } else {
            goNext(out);
        }
    }

    private boolean choosing() {
        return phase.isChoosing();
    }

    private boolean allPicked() {
        return players.stream().filter(RunPlayer::connected).allMatch(player -> picked.contains(player.nickname()));
    }

    /** 다음 칸이 하나면 투표 없이 바로 가고(FR-009), 여럿이면 투표를 연다. */
    private void goNext(List<Outgoing> out) {
        List<String> next = map.next(node);
        if (next.size() == 1) {
            enter(next.getFirst(), out);
            return;
        }
        seqBase = timerSeq() + 1;
        phase = RunPhase.VOTE;
        options = next;
        votes.clear();
        out.add(all(state()));
    }

    private void enter(String id, List<Outgoing> out) {
        MapNode target = map.node(id);
        node = id;
        path.add(id);
        options = List.of();
        votes.clear();
        out.add(all(Message.runLog(RunEntries.LogEvent.MOVE, id, target.kind().name())));
        switch (target.kind()) {
            case REST -> rest(out);
            case CHEST -> openChest(out);
            case UPGRADE -> openChoice(RunPhase.UPGRADE, out, Run::upgradable);
            case SHOP -> openChoice(RunPhase.SHOP, out, player -> Rewards.offer(player.character(), false, random));
            default -> {
                if (target.kind().isTeamEvent()) openTeamVote(out);
                else startBattle(target.monster(), out);
            }
        }
    }

    /** 보상 종류는 팀 공통. 유물은 이미 가진 것을 덮어쓰지 않는다. */
    private void openChest(List<Outgoing> out) {
        switch (random.nextInt(relic == null ? 3 : 2)) {
            case 0 -> {
                for (RunPlayer player : players) {
                    if (player.connected()) apply(RunPhase.REWARD, player, Rewards.offer(player.character(), false, random).getFirst(), out);
                }
                goNext(out);
            }
            case 1 -> rest(out);
            default -> {
                var pool = TeamOffer.relics();
                gainRelic(pool.get(random.nextInt(pool.size())), out);
                out.add(all(Message.runLog(LogEvent.CHEST_RELIC, node, relic.name())));
                goNext(out);
            }
        }
    }

    private void openTeamVote(List<Outgoing> out) {
        seqBase = timerSeq() + 1;
        phase = RunPhase.EVENT;
        if (TeamVoteKind.at(map.node(node).kind()) == TeamVoteKind.RELIC) relicOffers = drawRelics();
        options = teamOptions();
        out.add(all(state()));
    }

    /** 팀 유물 후보에서 서로 다른 둘을 무작위로 뽑는다. 첫 항목이 무투표 기본값이 된다. */
    private List<TeamOffer> drawRelics() {
        List<TeamOffer> pool = new ArrayList<>(TeamOffer.relics());
        List<TeamOffer> drawn = new ArrayList<>();
        while (drawn.size() < RELIC_OFFER_COUNT && !pool.isEmpty()) {
            drawn.add(pool.remove(random.nextInt(pool.size())));
        }
        return List.copyOf(drawn);
    }

    private List<String> teamOptions() {
        TeamVoteKind kind = TeamVoteKind.at(map.node(node).kind());
        List<TeamOffer> candidates = kind == TeamVoteKind.RELIC ? relicOffers : kind.offers();
        List<String> available = candidates.stream()
                .filter(offer -> switch (offer) {
                    case UPGRADE -> players.stream().filter(RunPlayer::connected).allMatch(player ->
                            player.hp() > eventCost(offer, player)
                                    && player.deck().stream().anyMatch(card -> card.card().canUpgrade()));
                    case REMOVE -> players.stream().filter(RunPlayer::connected).allMatch(player ->
                            player.hp() > eventCost(offer, player) && player.deck().size() > MIN_DECK_SIZE);
                    case TRAINING_FOCUS, SPRING_BATHE -> everyoneUpgradable(1);
                    case TRAINING_SPAR -> everyoneUpgradable(2);
                    case ELDER_ADVICE, LAIR_BAIT -> players.stream().filter(RunPlayer::connected)
                            .allMatch(player -> player.deck().size() > MIN_DECK_SIZE);
                    default -> true;
                }).map(TeamOffer::name).toList();
        // 선택지가 모두 막히면 HP·덱을 건드리지 않는 무료 통과만 남겨 투표가 비지 않게 한다.
        return available.isEmpty() ? List.of(TeamOffer.EVENT_PASS.name()) : available;
    }

    /** 연결된 팀원 모두 서로 다른 강화 가능 카드를 {@code count}장 이상 가졌는지. */
    private boolean everyoneUpgradable(int count) {
        return players.stream().filter(RunPlayer::connected).allMatch(player ->
                player.deck().stream().filter(card -> card.card().canUpgrade()).count() >= count);
    }

    /** 이벤트 HP 양. 약초 지도는 약초 회복을 늘리고, 숫돌은 강화·정리 비용을 없앤다. */
    private int eventCost(TeamOffer offer, RunPlayer player) {
        if (offer == TeamOffer.HERBS && relic == TeamOffer.RELIC_HERB_MAP) {
            return Math.max(1, player.maxHp() * HERB_MAP_PERCENT / 100);
        }
        if ((offer == TeamOffer.UPGRADE || offer == TeamOffer.REMOVE) && relic == TeamOffer.RELIC_WHETSTONE) {
            return 0;
        }
        return offer.hpAmount(player.maxHp());
    }

    private void finishTeamVote(String choice, List<Outgoing> out) {
        TeamOffer offer = TeamOffer.valueOf(choice);
        votes.clear();
        options = List.of();
        out.add(all(Message.runLog(LogEvent.EVENT_RESULT, node, offer.name())));
        if (offer.isRelic()) {
            gainRelic(offer, out);
            goNext(out);
            return;
        }
        switch (offer) {
            case HERBS -> {
                applyEventHp(offer, true, out);
                goNext(out);
            }
            case UPGRADE -> {
                applyEventHp(offer, false, out);
                openChoice(RunPhase.UPGRADE, out, Run::upgradable);
            }
            case REMOVE -> {
                applyEventHp(offer, false, out);
                openChoice(RunPhase.REMOVE, out, Run::removable);
            }
            case AMBUSH_FIGHT -> eventBattle(MonsterKind.GOBLIN, out);
            case CAMP_SKIP -> {
                if (relic == TeamOffer.RELIC_TENT) healLiving(LEAVE_HEAL_PERCENT, out);
                goNext(out);
            }
            case AMBUSH_SKIP -> {
                if (relic == TeamOffer.RELIC_DETOUR) healLiving(LEAVE_HEAL_PERCENT, out);
                goNext(out);
            }
            // ---- 016: 새 이벤트 9종 ----
            case SPRING_DRINK, NEST_GATHER -> {
                applyEventHp(offer, true, out);
                goNext(out);
            }
            case SPRING_BATHE -> {
                randomUpgrades(1, out);
                goNext(out);
            }
            case SHRINE_PRAY -> {
                healLowest(offer, out);
                goNext(out);
            }
            case SHRINE_OFFER -> {
                loseHp(player -> offer.hpAmount(player.maxHp()), LogEvent.HP_COST, out);
                openChoice(RunPhase.REWARD, out, player -> Rewards.offer(player.character(), true, random));
            }
            case NEST_RAID -> eventBattle(MonsterKind.ACORN, out);
            case CAVE_SNEAK -> {
                loseHp(player -> offer.hpAmount(player.maxHp()), LogEvent.HP_COST, out);
                goNext(out);
            }
            case CAVE_EXPLORE -> eventBattle(MonsterKind.SPORE, out);
            case LAIR_BAIT -> {
                randomRemoval(out);
                goNext(out);
            }
            case LAIR_FIGHT -> eventBattle(MonsterKind.CHIMERA, out);
            case TRAINING_FOCUS -> openChoice(RunPhase.UPGRADE, out, Run::upgradable);
            case TRAINING_SPAR -> {
                loseHp(player -> offer.hpAmount(player.maxHp()), LogEvent.HP_COST, out);
                randomUpgrades(2, out);
                goNext(out);
            }
            case LIBRARY_STUDY ->
                    openChoice(RunPhase.REWARD, out, player -> Rewards.offer(player.character(), false, random));
            case LIBRARY_COPY -> {
                loseHp(player -> offer.hpAmount(player.maxHp()), LogEvent.HP_COST, out);
                openChoice(RunPhase.REWARD, out, this::copyCandidates);
            }
            case BOX_PRY -> {
                loseHp(player -> offer.hpAmount(player.maxHp()), LogEvent.HP_COST, out);
                randomGain(out);
                goNext(out);
            }
            case BOX_OPEN -> {
                if (random.nextBoolean()) {
                    applyEventHp(offer, true, out);
                } else {
                    loseHp(player -> Math.max(1, player.maxHp() * BOX_DAMAGE_PERCENT / 100), LogEvent.HP_COST, out);
                }
                goNext(out);
            }
            case ELDER_TEA -> {
                healWounded(offer, out);
                goNext(out);
            }
            case ELDER_ADVICE -> openChoice(RunPhase.REMOVE, out, Run::removable);
            case EVENT_PASS -> goNext(out);
            default -> throw new IllegalStateException("처리하지 않은 팀 선택: " + offer);
        }
    }

    /** 팀 유물은 한 판에 하나다. 즉시 효과가 있는 유물은 여기서 적용한다. */
    private void gainRelic(TeamOffer offer, List<Outgoing> out) {
        relic = offer;
        if (offer == TeamOffer.RELIC_ACORN) {
            for (RunPlayer player : players) {
                if (!player.connected()) continue;
                player.raiseMaxHp(ACORN_MAX_HP);
                int before = player.hp();
                player.setHp(before + ACORN_MAX_HP);
                out.add(all(Message.runLog(LogEvent.HEAL, player.nickname(), String.valueOf(player.hp() - before))));
            }
        }
    }

    /** 연결되어 있고 쓰러지지 않은 팀원 모두 최대 HP의 percent%(내림, 최소 1) 회복. */
    private void healLiving(int percent, List<Outgoing> out) {
        for (RunPlayer player : players) {
            if (!player.connected() || player.hp() == 0) continue;
            int before = player.hp();
            player.setHp(before + Math.max(1, player.maxHp() * percent / 100));
            out.add(all(Message.runLog(LogEvent.HEAL, player.nickname(), String.valueOf(player.hp() - before))));
        }
    }

    /** 같은 칸에서 전투만 연다. 새 칸을 지난 것으로 경로에 다시 넣지 않는다. 승리하면 일반 전투 보상. */
    private void eventBattle(MonsterKind monster, List<Outgoing> out) {
        out.add(all(Message.runLog(LogEvent.MOVE, node, NodeKind.BATTLE.name())));
        startBattle(monster, out);
    }

    /** 살아 있는 팀원이 HP를 잃는다. 이벤트로는 HP가 1 아래로 내려가지 않는다. */
    private void loseHp(Function<RunPlayer, Integer> amount, LogEvent event, List<Outgoing> out) {
        for (RunPlayer player : players) {
            if (!player.connected() || player.hp() == 0) continue;
            int before = player.hp();
            player.setHp(Math.max(1, before - amount.apply(player)));
            out.add(all(Message.runLog(event, player.nickname(), String.valueOf(before - player.hp()))));
        }
    }

    private void heal(RunPlayer player, int amount, List<Outgoing> out) {
        int before = player.hp();
        player.setHp(before + amount);
        out.add(all(Message.runLog(LogEvent.HEAL, player.nickname(), String.valueOf(player.hp() - before))));
    }

    /** HP 비율이 가장 낮은 살아 있는 팀원 한 명(같으면 들어온 순서가 빠른 사람)을 회복한다. */
    private void healLowest(TeamOffer offer, List<Outgoing> out) {
        players.stream().filter(player -> player.connected() && player.hp() > 0)
                .min(Comparator.comparingDouble(player -> (double) player.hp() / player.maxHp()))
                .ifPresent(player -> heal(player, offer.hpAmount(player.maxHp()), out));
    }

    /** HP가 최대 HP의 절반 이하인 살아 있는 팀원만 회복한다. */
    private void healWounded(TeamOffer offer, List<Outgoing> out) {
        for (RunPlayer player : players) {
            if (player.connected() && player.hp() > 0 && player.hp() * 2 <= player.maxHp()) {
                heal(player, offer.hpAmount(player.maxHp()), out);
            }
        }
    }

    /** 각자 강화할 수 있는 카드 중 무작위로 {@code count}장(서로 다른 카드)을 강화한다. */
    private void randomUpgrades(int count, List<Outgoing> out) {
        for (RunPlayer player : players) {
            if (!player.connected()) continue;
            List<Card> candidates = new ArrayList<>(player.deck().stream().filter(card -> card.card().canUpgrade()).toList());
            boolean changed = false;
            for (int i = 0; i < count && !candidates.isEmpty(); i++) {
                Card chosen = candidates.remove(random.nextInt(candidates.size()));
                Card upgraded = new Card(chosen.id(), chosen.card().upgrade());
                player.replaceCard(upgraded);
                out.add(all(Message.runLog(LogEvent.UPGRADE, player.nickname(), upgraded.card().key())));
                changed = true;
            }
            if (changed) sendDeck(player, out);
        }
    }

    /** 덱이 최소 장수보다 많은 팀원은 무작위 카드 한 장을 잃는다. */
    private void randomRemoval(List<Outgoing> out) {
        for (RunPlayer player : players) {
            if (!player.connected() || player.deck().size() <= MIN_DECK_SIZE) continue;
            List<Card> deck = player.deck();
            Card lost = deck.get(random.nextInt(deck.size()));
            player.removeCard(lost.id());
            out.add(all(Message.runLog(LogEvent.REMOVE, player.nickname(), lost.card().key())));
            sendDeck(player, out);
        }
    }

    /** 각자 일반 보상 가중치로 카드 한 장을 바로 얻는다. */
    private void randomGain(List<Outgoing> out) {
        for (RunPlayer player : players) {
            if (!player.connected()) continue;
            Card card = new Card("c" + nextCardId, Rewards.offer(player.character(), false, random).getFirst().card());
            nextCardId += 1;
            player.addCard(card);
            out.add(all(Message.runLog(LogEvent.GAIN, player.nickname(), card.card().key())));
            sendDeck(player, out);
        }
    }

    /** 비법서 베끼기 후보: 내 덱에서 무작위 최대 3장. 고르면 같은 카드를 새 번호로 하나 더 얻는다. */
    private List<ChoiceOption> copyCandidates(RunPlayer player) {
        List<Card> deck = new ArrayList<>(player.deck());
        Collections.shuffle(deck, random);
        List<ChoiceOption> options = new ArrayList<>();
        for (int i = 0; i < Math.min(Rewards.COUNT, deck.size()); i++) {
            options.add(new ChoiceOption(Rewards.PREFIX + (i + 1), deck.get(i).card()));
        }
        return options;
    }

    private void applyEventHp(TeamOffer offer, boolean heal, List<Outgoing> out) {
        for (RunPlayer player : players) {
            if (!player.connected() || player.hp() == 0) continue;
            int before = player.hp();
            int amount = eventCost(offer, player);
            if (amount == 0) continue;
            player.setHp(heal ? before + amount : before - amount);
            out.add(all(Message.runLog(heal ? LogEvent.HEAL : LogEvent.HP_COST, player.nickname(),
                    String.valueOf(Math.abs(player.hp() - before)))));
        }
    }

    private void startBattle(MonsterKind monster, List<Outgoing> out) {
        List<Seat> seats = players.stream().map(RunPlayer::toSeat).toList();
        if (seats.stream().noneMatch(Seat::canFight)) {
            end(RunPhase.DEFEAT, out);
            return;
        }
        seqBase = timerSeq() + 1;
        battle = new Battle(seats, monster, random, statistics, startShield(), rescue, difficulty);
        phase = RunPhase.BATTLE;
        BattleResult.Accepted start = (BattleResult.Accepted) battle.start();
        start.hands().forEach((nickname, message) -> out.add(to(nickname, message)));
        start.toAll().forEach(message -> out.add(all(message)));
        out.add(all(state()));
    }

    /** 첫 라운드 보호막. 나무 방패는 모든 전투, 토벌 깃발은 보스 칸 전투에만. */
    private int startShield() {
        if (relic == TeamOffer.RELIC_SHIELD) return SHIELD_RELIC_AMOUNT;
        NodeKind kind = map.node(node).kind();
        boolean boss = kind == NodeKind.MID_BOSS || kind == NodeKind.FINAL_BOSS;
        return relic == TeamOffer.RELIC_BANNER && boss ? BANNER_SHIELD_AMOUNT : 0;
    }

    /** FR-007: 연결된 사람의 표만 센다. 동점이면 P1의 표, 아니면 동점 칸 중 앞 칸. 표가 없으면 첫 칸. */
    private void resolveVote(List<Outgoing> out) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        options.forEach(option -> counts.put(option, 0));
        for (RunPlayer player : players) {
            String chosen = votes.get(player.nickname());
            if (player.connected() && chosen != null && counts.containsKey(chosen)) {
                counts.merge(chosen, 1, Integer::sum);
            }
        }
        int best = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        List<String> tied = counts.entrySet().stream().filter(entry -> entry.getValue() == best)
                .map(Map.Entry::getKey).toList();
        String p1Vote = p1Vote();
        String chosen = p1Vote != null && tied.contains(p1Vote) ? p1Vote : tied.getFirst();
        if (phase == RunPhase.EVENT) finishTeamVote(chosen, out);
        else enter(chosen, out);
    }

    /** P1: 연결된 사람 중 들어온 순서가 가장 빠른 사람. */
    private String p1Vote() {
        return players.stream().filter(RunPlayer::connected).findFirst()
                .map(player -> votes.get(player.nickname())).orElse(null);
    }

    private boolean allVoted() {
        return players.stream().filter(RunPlayer::connected).allMatch(player -> votes.containsKey(player.nickname()));
    }

    private void end(RunPhase result, List<Outgoing> out) {
        seqBase = timerSeq() + 1;
        phase = result;
        battle = null;
        options = List.of();
        votes.clear();
        offers.clear();
        picked.clear();
        out.add(all(statistics.snapshot().toMessage()));
        out.add(all(state()));
    }

    /** 지금 상태. 마감이 있으면 남은 시간 자리에 제한 시간 전체를 넣고, GameLoop가 보내기 직전에 고친다. */
    private Message state() {
        return snapshot(timerLimitMs());
    }

    private Optional<RunPlayer> find(String nickname) {
        return players.stream().filter(player -> player.nickname().equals(nickname)).findFirst();
    }
}
