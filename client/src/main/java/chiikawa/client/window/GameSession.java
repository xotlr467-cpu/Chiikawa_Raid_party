package chiikawa.client.window;

import chiikawa.client.BattleView;
import chiikawa.client.RoomView;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.RejectCode;
import java.util.Objects;
import java.util.Optional;

/**
 * 창 하나의 화면 상태. 받은 메시지로 어느 화면을 보일지와 알림을 정하고, 서버 상태는 RoomView·BattleView에 맡긴다.
 * JavaFX를 모르며 화면 스레드에서만 부른다. 상태가 바뀌면 등록한 Runnable을 한 번 부른다.
 */
public final class GameSession {
    static final String DISCONNECTED_TEXT = "서버와 연결이 끊어졌습니다";
    static final String BAD_MESSAGE_TEXT = "서버에서 읽을 수 없는 메시지를 받아 연결을 끊었습니다";

    private final Outbox outbox;
    private RoomView room = new RoomView();
    private BattleView battle = new BattleView();
    private ScreenState screen = ScreenState.CONNECT;
    private Notice notice;
    private Runnable listener = () -> {};

    public GameSession(Outbox outbox) {
        this.outbox = Objects.requireNonNull(outbox);
    }

    public void onChange(Runnable listener) {
        this.listener = Objects.requireNonNull(listener);
    }

    public ScreenState screen() { return screen; }
    public RoomView room() { return room; }
    public BattleView battle() { return battle; }
    public Optional<Notice> notice() { return Optional.ofNullable(notice); }

    /** 서버에서 받은 메시지 하나를 적용한다. */
    public void accept(Message message) {
        try {
            room.accept(message);
            battle.accept(message);
        } catch (RuntimeException exception) {
            // 읽을 수 없는 서버 메시지. 일부만 적용된 화면을 믿을 수 없으므로 연결을 끊고 처음으로 돌아간다.
            outbox.close();
            returnToConnect(new Notice(BAD_MESSAGE_TEXT, Notice.Kind.DISCONNECTED));
            changed();
            return;
        }
        switch (message.type()) {
            case WELCOME -> screen = ScreenState.LOBBY;
            // GAME_START 바로 뒤에 BATTLE_STATE가 오므로 첫 상태를 받을 때 전투 화면으로 간다.
            case BATTLE_STATE -> {
                if (screen == ScreenState.LOBBY) {
                    screen = ScreenState.BATTLE;
                }
            }
            case BATTLE_END -> screen = ScreenState.RESULT;
            case REJECT -> notice = new Notice(rejectText(message), Notice.Kind.REJECT);
            default -> { /* 나머지는 RoomView·BattleView 값으로만 화면에 보인다. */ }
        }
        changed();
    }

    /** 서버 쪽에서 연결이 끊겼다. */
    public void disconnected() {
        if (screen == ScreenState.CONNECT && notice != null && notice.kind() == Notice.Kind.REJECT) {
            // 입장을 거절한 서버가 연결을 끊은 경우. 거절 이유를 그대로 둔다.
            return;
        }
        returnToConnect(new Notice(DISCONNECTED_TEXT, Notice.Kind.DISCONNECTED));
        changed();
    }

    /** 서버에 연결하지 못했다. 접속 화면에 머물고 주소·포트를 알린다. */
    public void connectFailed(String host, int port) {
        notice = new Notice("서버에 연결할 수 없습니다 (" + host + ":" + port + ")", Notice.Kind.REJECT);
        changed();
    }

    /** 시간이 지난 알림을 지운다. 그 사이 새 알림이 왔으면 새 알림은 남긴다. */
    public void clearNotice(Notice expired) {
        if (notice != null && notice == expired) {
            notice = null;
            changed();
        }
    }

    private void returnToConnect(Notice reason) {
        // 다시 접속할 때 지난 방·전투 값이 섞이지 않게 새로 만든다 (SC-009).
        room = new RoomView();
        battle = new BattleView();
        screen = ScreenState.CONNECT;
        notice = reason;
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
