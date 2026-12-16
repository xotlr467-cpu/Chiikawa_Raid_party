package chiikawa.client.window;

import chiikawa.common.protocol.ShopActions;
import chiikawa.client.BattleView;
import chiikawa.client.BattleLogText;
import chiikawa.client.RoomView;
import chiikawa.client.RunView;
import chiikawa.common.model.CardRef;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterKind;
import chiikawa.common.model.NodeKind;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import chiikawa.common.protocol.ChatRules;
import chiikawa.common.protocol.Protocol;
import java.util.ArrayList;
import chiikawa.common.protocol.RunEntries;
import java.util.Objects;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * 창 하나의 화면 상태. 받은 메시지로 어느 화면을 보일지와 알림을 정하고, 서버 상태는 RoomView·BattleView에 맡긴다.
 * JavaFX를 모르며 화면 스레드에서만 부른다. 상태가 바뀌면 등록한 Runnable을 한 번 부른다.
 */
public final class GameSession {
    static final String DISCONNECTED_TEXT = "서버와 연결이 끊어졌습니다";
    static final String BAD_MESSAGE_TEXT = "서버에서 읽을 수 없는 메시지를 받아 연결을 끊었습니다";
    static final String UNREADY_FIRST_TEXT = "먼저 준비를 취소하세요";
    static final String BAD_PORT_TEXT = "포트는 1~65535 사이의 숫자로 입력하세요";

    /** 이 거절을 받으면 서버가 더는 받아 주지 않으므로 연결을 닫는다. 닉네임 거절은 연결을 두고 다시 시도한다. */
    private static final Set<String> CLOSING_HELLO_REJECTS = Set.of(
            RejectCode.ROOM_FULL.name(), RejectCode.GAME_IN_PROGRESS.name(), RejectCode.VERSION_MISMATCH.name(),
            RejectCode.RESUME_INVALID.name(), RejectCode.RESUME_BUSY.name());

    private final Outbox outbox;
    private RoomView room = new RoomView();
    private BattleView battle = new BattleView();
    private RunView run = new RunView();
    private ScreenState screen = ScreenState.CONNECT;
    private Notice notice;
    /** 연결을 열었거나 여는 중이다. 닉네임 거절 뒤에는 이 연결로 HELLO만 다시 보낸다. */
    private boolean connectionOpen;
    private String connectedHost;
    private int connectedPort;
    // 서버가 이 창에만 발급한 값. 명시적으로 나가거나 다른 주소로 접속할 때 폐기한다.
    private String sessionToken;
    private String resumeNickname;
    private long resumeDeadline;
    private final LongSupplier nanoTime;
    /** HELLO를 보내고 답을 기다린다. 그동안 접속 버튼을 다시 누를 수 없다. */
    private boolean connecting;
    private List<StateChange> changes = List.of();
    private final List<MotionEvent> motions = new ArrayList<>();
    private final List<AttackApproach> approaches = new ArrayList<>();

    /** 아직 내지 않은 효과음. 같은 소리는 한 번만 담는다. */
    private final List<SoundCue> sounds = new ArrayList<>();

    List<MotionEvent> takeMotions() {
        var pending = List.copyOf(motions);
        motions.clear();
        return pending;
    }

    /** 확정된 공격의 다가가기 연출. 동작(takeMotions)과 같은 때 한 번만 꺼낸다. */
    List<AttackApproach> takeApproaches() {
        var pending = List.copyOf(approaches);
        approaches.clear();
        return pending;
    }

    /** 승인된 전투 기록으로 고른 협동 콤보. 동작(takeMotions)과 같은 때 한 번만 꺼낸다. */
    private final CoopCombo combo = new CoopCombo();

    List<CoopCombo.Burst> takeCombos() {
        return combo.take();
    }

    /** 효과음은 한 번만 꺼낸다. 다른 일로 화면을 다시 그려도 되풀이되지 않는다. */
    List<SoundCue> takeSounds() {
        var pending = List.copyOf(sounds);
        sounds.clear();
        return pending;
    }

    private void sound(SoundCue cue) {
        if (!sounds.contains(cue)) sounds.add(cue);
    }
    private TargetSelection targetSelection;
    private boolean choicePending;
    private List<String> rematchReady = List.of();
    private List<String> rematchWaiting = List.of();
    private boolean rematchPending;
    /** START를 보내고 서버 답(ROOM_STATE·REJECT)을 기다린다. 그동안 다시 보내지 않는다. */
    private boolean startPending;
    private Runnable listener = () -> {};
    public record ChatEntry(String nickname, String text) {
        @Override public String toString() { return "[" + nickname + "] " + text; }
    }
    private final List<ChatEntry> chatEntries = new ArrayList<>();
    /** 이 방에서 받은 채팅 수. 100개 상한과 관계없이 늘고, 접속 화면으로 돌아가면 0이다 (007). */
    private int chatReceived;
    private long lastRttMs = -1;

    public OptionalLong lastRttMs() {
        return lastRttMs < 0 ? OptionalLong.empty() : OptionalLong.of(lastRttMs);
    }

    /** ConnectionOutbox가 화면 스레드에서만 부른다. Notice·게임 상태를 바꾸지 않는다. */
    public void latencyMeasured(long value) {
        if (screen == ScreenState.CONNECT || value < 0) return;
        lastRttMs = value;
        changed();
    }

    public List<ChatEntry> chatEntries() { return List.copyOf(chatEntries); }
    public int chatReceived() { return chatReceived; }
    public boolean canChat() { return screen != ScreenState.CONNECT; }

    /** 채팅은 차례·선택 상태를 건드리지 않는다. 목록에는 서버 응답만 추가한다. */
    public boolean sendChat(String text) {
        if (!canChat()) return false;
        RejectCode invalid = ChatRules.validate(text);
        if (invalid != null) {
            notice = new Notice(invalid.defaultMessage(), Notice.Kind.INFO);
            changed();
            return false;
        }
        outbox.send(Message.chat(ChatRules.normalize(text)));
        return true;
    }

    public GameSession(Outbox outbox) {
        this(outbox, System::nanoTime);
    }

    GameSession(Outbox outbox, LongSupplier nanoTime) {
        this.nanoTime = Objects.requireNonNull(nanoTime);
        this.outbox = Objects.requireNonNull(outbox);
    }

    private void forgetSession() {
        sessionToken = null;
        resumeNickname = null;
    }

    /** 같은 주소, 포트, 닉네임으로만 재접속을 제안한다. 최종 만료 판단은 서버에서 한다. */
    long resumeSeconds(String host, String portText, String nickname) {
        if (resumeNickname == null || screen != ScreenState.CONNECT) return 0;
        long remaining = resumeDeadline - nanoTime.getAsLong();
        if (remaining <= 0) {
            forgetSession();
            return 0;
        }
        if (!connectedHost.equals(host.trim()) || !resumeNickname.equals(nickname.strip())) return 0;
        try {
            if (Integer.parseInt(portText.trim()) != connectedPort) return 0;
        } catch (NumberFormatException invalidPort) {
            return 0;
        }
        return TimeUnit.NANOSECONDS.toSeconds(remaining - 1) + 1;
    }

    public void onChange(Runnable listener) {
        this.listener = Objects.requireNonNull(listener);
    }

    public ScreenState screen() { return screen; }
    public RoomView room() { return room; }
    public BattleView battle() { return battle; }
    public RunView run() { return run; }
    public Optional<Notice> notice() { return Optional.ofNullable(notice); }
    public boolean connecting() { return connecting; }

    public List<String> rematchWaiting() { return rematchWaiting; }
    public boolean rematchPending() { return rematchPending; }
    public boolean canRematch() {
        return screen == ScreenState.RESULT && run.isOver() && !rematchPending
                && !rematchReady.contains(room.nickname());
    }
    public void rematch() {
        if (!canRematch()) return;
        rematchPending = true;
        sound(SoundCue.TAP);
        request(Message.rematch());
    }

    public boolean canAct() {
        return screen == ScreenState.BATTLE && battle.isMyTurn()
                && run.phase().map(phase -> phase == RunPhase.BATTLE).orElse(true)
                && battle.players().stream().anyMatch(player -> player.nickname().equals(battle.nickname())
                        && "ALIVE".equals(player.state()));
    }

    public boolean choicePending() { return choicePending; }

    public boolean canChoose() {
        return screen == ScreenState.CHOICE && !choicePending && run.choiceKind().isPresent()
                && run.waiting().contains(room.nickname());
    }

    public boolean waitingForOthers() {
        return screen == ScreenState.CHOICE && !run.waiting().contains(room.nickname());
    }

    public void vote(String node) {
        if ((screen != ScreenState.MAP && screen != ScreenState.EVENT) || !run.options().contains(node)) return;
        sound(SoundCue.TAP);
        request(Message.vote(node));
    }

    public void choose(String option) {
        if (!canChoose() || (!Message.SKIP.equals(option)
                && !(run.phase().orElse(null) == RunPhase.SHOP && ShopActions.isAction(option))
                && run.choices().stream().noneMatch(choice -> choice.id().equals(option)))) return;
        choicePending = true;
        sound(SoundCue.TAP);
        request(Message.choose(option));
    }

    public void skip() { choose(Message.SKIP); }

    /** 014: 서버가 알려 준 잔액으로 살 수 있는 후보인지. 상점이 아닌 후보는 언제나 참이다. 최종 판단은 서버가 한다. */
    public boolean canAfford(String option) {
        return run.priceOf(option).map(price -> run.gold().orElse(0) >= price).orElse(true);
    }

    /** Animation events are consumed once; unrelated refreshes must not replay them. */
    public List<StateChange> takeChanges() {
        var pending = changes;
        changes = List.of();
        return pending;
    }

    public List<String> battleLogLines() {
        String monsterName = battle.monster() == null ? null : battle.monster().name();
        return battle.logs().stream().map(log -> BattleLogText.format(log, monsterName)).toList();
    }

    public Optional<TargetSelection> targetSelection() { return Optional.ofNullable(targetSelection); }

    public void endTurn() {
        if (!canAct()) {
            unavailable();
            return;
        }
        targetSelection = null;
        sound(SoundCue.TAP);
        request(Message.endTurn());
    }

    boolean canRescue(String nickname) {
        return canAct() && targetSelection == null && battle.rescueAvailable()
                && battle.players().stream().anyMatch(p -> p.nickname().equals(nickname) && p.state().equals("DOWN"))
                && battle.players().stream().anyMatch(p -> p.nickname().equals(battle.nickname()) && p.energy() >= Message.RESCUE_COST);
    }

    void rescue(String nickname) {
        if (canRescue(nickname)) request(Message.play(Message.RESCUE, nickname));
    }

    public void playCard(String cardId) {
        clearExpiringNotice();
        targetSelection = null;
        var card = battle.hand().stream().filter(entry -> entry.id().equals(cardId)).findFirst();
        if (!canAct() || card.isEmpty()) {
            unavailable();
            return;
        }
        var choice = CardChoice.from(card.get(), battle);
        if (choice.needsTarget()) {
            targetSelection = TargetSelection.start(cardId, battle).orElse(null);
            if (targetSelection != null) sound(SoundCue.TAP);
            changed();
        } else {
            // 카드 소리는 서버가 사용을 알릴 때(BATTLE_LOG) 한 번만 낸다.
            request(Message.play(cardId));
        }
    }

    public void chooseTarget(String nickname) {
        if (targetSelection == null) return;
        targetSelection = targetSelection.refresh(battle, screen).orElse(null);
        if (targetSelection == null || !targetSelection.candidates().contains(nickname)) {
            changed();
            return;
        }
        String cardId = targetSelection.cardId();
        targetSelection = null;
        request(Message.play(cardId, nickname));
    }

    public void cancelTarget() {
        clearExpiringNotice();
        targetSelection = null;
        changed();
    }

    private void unavailable() {
        sound(SoundCue.ERROR);
        notice = new Notice("지금은 카드와 턴 종료를 사용할 수 없습니다", Notice.Kind.INFO);
        changed();
    }

    /** 방 목록에서 내 줄. 입장 전이면 빈 값. */
    public Optional<PlayerEntry> me() {
        String nickname = room.nickname();
        return room.players().stream().filter(entry -> entry.nickname().equals(nickname)).findFirst();
    }

    // 접속·로비 조작 (contracts/screens.md 1·2번)

    /** 접속 버튼. 앞뒤 공백은 뺀다. 닉네임 규칙은 서버가 판단한다. */
    public void connect(String host, String portText, String nickname) {
        if (connecting || screen != ScreenState.CONNECT) {
            return;
        }
        // 끊김 알림도 다시 접속하면 지운다. 새 결과(거절·실패)는 새 알림으로 온다.
        notice = null;
        int port;
        try {
            port = Integer.parseInt(portText.trim());
        } catch (NumberFormatException exception) {
            port = -1;
        }
        if (port < 1 || port > 65535) {
            sound(SoundCue.ERROR);
            notice = new Notice(BAD_PORT_TEXT, Notice.Kind.INFO);
            changed();
            return;
        }
        boolean resume = resumeSeconds(host, portText, nickname) > 0;
        Message hello = resume ? Message.resumeHello(resumeNickname, sessionToken)
                : Message.helloWithResume(nickname.trim());
        try {
            new chiikawa.common.protocol.MessageCodec().encode(hello);
        } catch (chiikawa.common.protocol.MessageFormatException exception) {
            sound(SoundCue.ERROR);
            notice = new Notice("닉네임에 구분자나 줄바꿈을 사용할 수 없습니다", Notice.Kind.INFO);
            changed();
            return;
        }
        if (!resume) forgetSession();
        connecting = true;
        sound(SoundCue.TAP);
        if (connectionOpen && host.trim().equals(connectedHost) && port == connectedPort) {
            outbox.send(hello);
        } else {
            if (connectionOpen) outbox.close();
            connectedHost = host.trim();
            connectedPort = port;
            connectionOpen = true;
            outbox.connect(host.trim(), port, hello);
        }
        changed();
    }

    public void select(Character character) {
        clearExpiringNotice();
        sound(SoundCue.TAP);
        outbox.send(Message.select(character));
        if (me().map(PlayerEntry::ready).orElse(false)) {
            // 서버가 거절하지만, 무엇을 하면 되는지 먼저 알려 준다(FR-005).
            notice = new Notice(UNREADY_FIRST_TEXT, Notice.Kind.INFO);
        }
        changed();
    }

    void changeDifficulty(chiikawa.common.model.Difficulty difficulty) {
        if (room.canChangeDifficulty()) {
            request(Message.difficulty(difficulty));
        }
    }

    public void ready() {
        sound(SoundCue.TAP);
        request(Message.ready());
    }

    public void unready() {
        sound(SoundCue.TAP);
        request(Message.unready());
    }

    /** 012: 방장에게만 시작 단추를 보인다. */
    public boolean showsStart() {
        return screen == ScreenState.LOBBY && room.isLeader();
    }

    /** 012: 방장이고 지금 방의 모두가 준비했으며 보낸 START의 답을 기다리지 않을 때. 서버가 다시 검사한다. */
    public boolean canStart() {
        return screen == ScreenState.LOBBY && !startPending && room.canStart();
    }

    /**
     * 확인 창에서 예를 고른 뒤 부른다. 그사이 조건이 바뀌었으면 보내지 않는다.
     *
     * @return START를 보냈는지
     */
    public boolean startGame() {
        if (!canStart()) {
            changed();
            return false;
        }
        startPending = true;
        sound(SoundCue.TAP);
        request(Message.start());
        return true;
    }

    /** 나가기. LEAVE를 보내고 연결을 닫은 뒤 접속 화면으로 간다. */
    public void leave() {
        outbox.send(Message.leave());
        outbox.close();
        returnToConnect(null);
        changed();
    }

    private void request(Message message) {
        clearExpiringNotice();
        outbox.send(message);
        changed();
    }

    /** 서버에서 받은 메시지 하나를 적용한다. */
    public void accept(Message message) {
        var previousPhase = run.phase();
        boolean wasRefreshed = run.shopRefreshed();
        var previousScreen = screen;
        // MOVE precedes HAND and BATTLE_STATE. Reset here so the new hand is retained.
        if (message.type() == MessageType.RUN_LOG && message.field(Message.EVENT).orElse("").equals("MOVE")
                && Set.of("BATTLE", "MID_BOSS", "FINAL_BOSS").contains(message.field(Message.VALUE).orElse(""))) {
            battle = new BattleView();
            if (room.nickname() != null) battle.accept(Message.welcome(room.nickname()));
            changes = List.of();
            motions.clear();
            approaches.clear();
            combo.reset();
            targetSelection = null;
        }
        var previous = message.type() == MessageType.BATTLE_STATE ? StateChange.Snapshot.capture(battle) : null;
        int previousBossPhase = battle.bossPhase();
        try {
            room.accept(message);
            battle.accept(message);
            run.accept(message);
            if (message.type() == MessageType.REMATCH_STATE && screen == ScreenState.RESULT) {
                var ready = RunEntries.decodeIds(message.field(Message.READY).orElseThrow());
                var waiting = RunEntries.decodeIds(message.field(Message.WAITING).orElseThrow());
                rematchReady = ready;
                rematchWaiting = waiting;
                rematchPending = false;
            }
        } catch (RuntimeException exception) {
            // 읽을 수 없는 서버 메시지. 일부만 적용된 화면을 믿을 수 없으므로 연결을 끊고 처음으로 돌아간다.
            outbox.close();
            returnToConnect(new Notice(BAD_MESSAGE_TEXT, Notice.Kind.DISCONNECTED));
            changed();
            return;
        }
        switch (message.type()) {
            case BATTLE_LOG -> {
                if (screen == ScreenState.BATTLE) {
                    if (Message.RESCUE.equals(message.field(Message.ACTION).orElse(""))) {
                        notice = new Notice(chiikawa.client.BattleLogText.format(message, null) + " · 팀 구조 사용 완료", Notice.Kind.INFO);
                        sound(SoundCue.HEAL);
                    }
                    motions.addAll(MotionEvent.from(message));
                    AttackApproach.from(message).ifPresent(approaches::add);
                    if ("ONGOING".equals(battle.result())) combo.log(message);
                    if (isCard(message.field(Message.ACTION).orElse(""))) sound(SoundCue.CARD);
                }
            }
            case CHAT_MESSAGE -> {
                if (canChat()) {
                    String nickname = message.field(Message.NICKNAME).orElse("");
                    String text = message.field(Message.TEXT).orElse(null);
                    if (Protocol.normalizeNickname(nickname).isEmpty() || ChatRules.validate(text) != null) {
                        outbox.close();
                        returnToConnect(new Notice(BAD_MESSAGE_TEXT, Notice.Kind.DISCONNECTED));
                    } else {
                        chatEntries.add(new ChatEntry(nickname, text));
                        chatReceived++;
                        if (chatEntries.size() > Protocol.CHAT_HISTORY_LIMIT) chatEntries.removeFirst();
                    }
                }
            }
            case ROOM_STATE -> {
                startPending = false;
                if (screen == ScreenState.RESULT && "WAITING".equals(room.phase())) {
                    battle = new BattleView();
                    if (room.nickname() != null) battle.accept(Message.welcome(room.nickname()));
                    run = new RunView();
                    changes = List.of();
                    motions.clear();
                    approaches.clear();
                    combo.reset();
                    targetSelection = null;
                    choicePending = false;
                    rematchReady = List.of();
                    rematchWaiting = List.of();
                    rematchPending = false;
                    notice = null;
                    screen = ScreenState.LOBBY;
                    sound(SoundCue.JOIN);
                }
            }
            case WELCOME -> {
                sessionToken = message.field(Message.SESSION).filter(value -> !value.isBlank()).orElse(null);
                resumeNickname = null;
                connecting = false;
                if (screen != ScreenState.LOBBY) sound(SoundCue.JOIN);
                screen = ScreenState.LOBBY;
            }
            // A new battle may start from map, reward, upgrade or directly after another battle.
            case BATTLE_STATE -> {
                changes = StateChange.between(previous, StateChange.Snapshot.capture(battle), battle.nickname());
                if ("ONGOING".equals(battle.result())) combo.sync(battle.players());
                else combo.endBattle();
                if (screen == ScreenState.LOBBY || screen == ScreenState.MAP
                        || screen == ScreenState.EVENT || screen == ScreenState.CHOICE) {
                    screen = ScreenState.BATTLE;
                }
                if (screen == ScreenState.BATTLE) battleSounds(previous);
                if (previousBossPhase == 1 && battle.bossPhase() == 2 && "ONGOING".equals(battle.result())) {
                    notice = new Notice("아노코 2페이즈 · 포효 뒤 전체 공격을 준비합니다", Notice.Kind.INFO);
                    sound(SoundCue.BATTLE_START);
                }
            }
            case BATTLE_END -> {
                combo.endBattle(); // 협동 강화는 전투 안에서만 이어진다.
                // 마지막 전투의 승리는 판 승리 가락(RUN_STATE)이 대신한다. 패배도 판 패배 가락 하나만 낸다.
                if (screen == ScreenState.BATTLE && "VICTORY".equals(battle.result()) && !finalBoss()) {
                    sound(SoundCue.BATTLE_WIN);
                }
            }
            // 004: BATTLE_END는 전투 하나의 끝이다. 결과 화면은 판이 끝났을 때(RUN_STATE)만 연다.
            case RUN_STATE -> {
                RunPhase phase = run.phase().orElseThrow();
                if (!previousPhase.equals(run.phase()) || !run.waiting().contains(room.nickname()) || screen != ScreenState.CHOICE
                        || !phase.isChoosing()) choicePending = false;
                if (phase.isOver()) {
                    if (previousScreen != ScreenState.RESULT && !previousPhase.equals(run.phase())) {
                        sound(phase == RunPhase.VICTORY ? SoundCue.RUN_VICTORY : SoundCue.RUN_DEFEAT);
                    }
                    screen = ScreenState.RESULT;
                } else if (phase == RunPhase.VOTE) {
                    screen = ScreenState.MAP;
                } else if (phase == RunPhase.EVENT) {
                    screen = ScreenState.EVENT;
                } else if (phase.isChoosing()) {
                    screen = ScreenState.CHOICE;
                }
            }
            case CHOICES -> {
                if (!wasRefreshed && run.shopRefreshed()) choicePending = false;
            }
            case RUN_LOG -> {
                // 같은 종류의 칸이 투표 없이 연속으로 나올 수도 있다.
                if ("MOVE".equals(message.field(Message.EVENT).orElse(""))) choicePending = false;
                if ("EVENT_RESULT".equals(message.field(Message.EVENT).orElse(""))) {
                    var offer = chiikawa.common.model.TeamOffer.valueOf(message.field(Message.VALUE).orElseThrow());
                    notice = offer.isRelic() ? new Notice("팀 유물 획득! · " + offer.title(), Notice.Kind.RELIC)
                            : switch (offer) {
                        case AMBUSH_SKIP -> new Notice("고블린을 피해 이동합니다.", Notice.Kind.AMBUSH_BYPASS);
                        case AMBUSH_FIGHT -> new Notice("고블린과의 전투를 시작합니다!", Notice.Kind.AMBUSH_FIGHT);
                        default -> new Notice(chiikawa.client.RunLogText.format(message), Notice.Kind.INFO);
                    };
                }
            }
            case REJECT -> {
                if (message.field(Message.REQUEST).orElse("").equals(MessageType.REMATCH.name())) rematchPending = false;
                if (message.field(Message.REQUEST).orElse("").equals(MessageType.CHOOSE.name())) choicePending = false;
                if (message.field(Message.REQUEST).orElse("").equals(MessageType.START.name())) startPending = false;
                notice = new Notice(rejectText(message), Notice.Kind.REJECT);
                sound(SoundCue.ERROR);
                if (message.field(Message.REQUEST).orElse("").equals(MessageType.HELLO.name())) {
                    helloRejected(message.field(Message.CODE).orElse(""));
                }
            }
            default -> { /* 나머지는 RoomView·BattleView 값으로만 화면에 보인다. */ }
        }
        if (targetSelection != null) {
            targetSelection = targetSelection.refresh(battle, screen).orElse(null);
        }
        changed();
    }

    /** 서버 쪽에서 연결이 끊겼다. */
    public void disconnected() {
        if (screen == ScreenState.CONNECT && notice != null && notice.kind() == Notice.Kind.REJECT) {
            // 입장을 거절한 서버가 연결을 끊은 경우. 거절 이유는 두고 다시 접속할 수 있게만 한다.
            connecting = false;
            connectionOpen = false;
            changed();
            return;
        }
        if (sessionToken != null && "IN_GAME".equals(room.phase())) {
            resumeNickname = room.nickname();
            resumeDeadline = nanoTime.getAsLong() + TimeUnit.SECONDS.toNanos(Protocol.RESUME_SECONDS);
        } else if (screen != ScreenState.CONNECT) {
            forgetSession();
        }
        // 재시도 중 통신이 또 끊기면 기존 만료 시각을 그대로 쓴다.
        resetViews(new Notice(DISCONNECTED_TEXT, Notice.Kind.DISCONNECTED));
        sound(SoundCue.ERROR);
        changed();
    }

    /** 서버에 연결하지 못했다. 접속 화면에 머물고 주소·포트를 알린다. */
    public void connectFailed(String host, int port) {
        connecting = false;
        connectionOpen = false;
        notice = new Notice("서버에 연결할 수 없습니다 (" + host + ":" + port + ")", Notice.Kind.REJECT);
        sound(SoundCue.ERROR);
        changed();
    }

    /** 시간이 지난 알림을 지운다. 그 사이 새 알림이 왔으면 새 알림은 남긴다. */
    public void clearNotice(Notice expired) {
        if (notice != null && notice == expired) {
            notice = null;
            changed();
        }
    }

    /** 서버가 확정한 전투 상태 변화로만 소리를 고른다. 새 전투의 첫 상태는 시작 소리 하나만 낸다. */
    private void battleSounds(StateChange.Snapshot previous) {
        if (previous == null) {
            if ("ONGOING".equals(battle.result())) sound(SoundCue.BATTLE_START);
            return;
        }
        for (var change : changes) {
            switch (change.kind()) {
                case HP_DOWN -> sound(BattleEntries.MONSTER_TARGET.equals(change.target()) ? SoundCue.HIT : SoundCue.HURT);
                case HP_UP -> sound(SoundCue.HEAL);
                case SHIELD_UP -> sound(SoundCue.SHIELD);
                case MY_TURN -> sound(SoundCue.TURN);
            }
        }
    }

    /** 판의 마지막 전투인지. 이 전투의 승리 소리는 판 승리 가락으로 대신한다. */
    private boolean finalBoss() {
        MonsterKind kind = battle.monsterKind();
        if (kind != null) return kind.tier() == MonsterKind.Tier.FINAL_BOSS;
        String node = run.node();
        return node != null && run.mapNode(node).map(entry -> entry.kind() == NodeKind.FINAL_BOSS).orElse(false);
    }

    private static boolean isCard(String action) {
        try {
            CardRef.parse(action);
            return true;
        } catch (IllegalArgumentException notCard) {
            return false;
        }
    }

    private void helloRejected(String code) {
        // 서버가 이전 연결의 끊김을 아직 감지하지 못했다면 남은 시간 안에 다시 시도한다.
        if (!RejectCode.RESUME_BUSY.name().equals(code)) forgetSession();
        connecting = false;
        if (CLOSING_HELLO_REJECTS.contains(code)) {
            outbox.close();
            connectionOpen = false;
        }
    }

    private void clearExpiringNotice() {
        if (notice != null && notice.expires()) {
            notice = null;
        }
    }

    private void returnToConnect(Notice reason) {
        forgetSession();
        resetViews(reason);
    }

    private void resetViews(Notice reason) {
        lastRttMs = -1;
        chatEntries.clear();
        chatReceived = 0;
        // 다시 접속할 때 지난 방·전투 값이 섞이지 않게 새로 만든다 (SC-009).
        room = new RoomView();
        battle = new BattleView();
        run = new RunView();
        changes = List.of();
        motions.clear();
        approaches.clear();
        combo.reset();
        sounds.clear();
        targetSelection = null;
        choicePending = false;
        rematchReady = List.of();
        rematchWaiting = List.of();
        rematchPending = false;
        startPending = false;
        screen = ScreenState.CONNECT;
        notice = reason;
        connecting = false;
        connectionOpen = false;
    }

    private static String rejectText(Message message) {
        Optional<String> text = message.field(Message.MESSAGE).filter(value -> !value.isBlank());
        if (text.isPresent()) {
            return text.get();
        }
        String code = message.field(Message.CODE).orElse("");
        for (RejectCode known : RejectCode.values()) {
            if (known.name().equals(code)) {
                return known.defaultMessage();
            }
        }
        return "요청이 거절되었습니다";
    }

    private void changed() {
        listener.run();
    }
}
