import chiikawa.client.ServerConnection;
import chiikawa.client.window.*;
import chiikawa.common.model.*;
import chiikawa.common.protocol.*;
import chiikawa.server.GameServer;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;

/** Actual TCP server + window session decisions, without requiring desktop input. */
public final class WindowRunSmoke {
    record Event(Peer peer, Message message) {}
    static final BlockingQueue<Event> events = new LinkedBlockingQueue<>();

    static final class Peer implements Outbox, AutoCloseable {
        final ServerConnection connection = new ServerConnection();
        final GameSession session = new GameSession(this);
        final Set<ScreenState> screens = EnumSet.noneOf(ScreenState.class);
        final chiikawa.common.model.Character character;
        String stamp = "";
        int rejects;
        MessageType pendingBattleRequest;

        Peer(int index, int port) {
            character = chiikawa.common.model.Character.values()[index];
            connection.setMessageListener(message -> events.add(new Event(this, message)));
            session.connect("localhost", Integer.toString(port), "smoke" + index);
        }
        public void connect(String host, int port, Message first) {
            try { connection.connect(host, port); connection.send(first); }
            catch (IOException ex) { throw new RuntimeException(ex); }
        }
        public void send(Message message) {
            if (message.type() == MessageType.PLAY || message.type() == MessageType.END_TURN) pendingBattleRequest = message.type();
            try { connection.send(message); }
            catch (IOException ex) { throw new RuntimeException(ex); }
        }
        public void close() { connection.close(); }

        void accept(Message message) {
            session.accept(message);
            if (message.type() == MessageType.BATTLE_STATE || message.type() == MessageType.REJECT) pendingBattleRequest = null;
            screens.add(session.screen());
            if (message.type() == MessageType.REJECT && ++rejects > 10) throw new AssertionError("반복 거절: " + message);
            if (session.notice().map(notice -> notice.kind() == Notice.Kind.DISCONNECTED).orElse(false))
                throw new AssertionError("상태 해석 실패: " + message);
        }

        void act(boolean bothJoined) {
            if (pendingBattleRequest != null) return;
            var run = session.run();
            var battle = session.battle();
            String next = session.screen() + ":" + run.phase() + ":" + run.node() + ":" + run.votes()
                    + ":" + run.waiting() + ":" + run.choices() + ":" + battle.round() + ":" + battle.turn()
                    + ":" + battle.hand() + ":" + battle.players() + ":" + session.room().players();
            if (next.equals(stamp)) return;
            stamp = next;
            switch (session.screen()) {
                case LOBBY -> {
                    if (!bothJoined) { stamp = ""; return; }
                    var me = session.me().orElseThrow();
                    if (me.character() == null) session.select(character);
                    else if (!me.ready()) session.ready();
                    // 012: 방장 창은 확인 창에서 예를 고른 것처럼 시작한다. 방장이 아니면 시작하지 못한다.
                    else if (session.canStart()) session.startGame();
                }
                case MAP -> {
                    if (run.voteOf(session.room().nickname()).isEmpty() && !run.options().isEmpty()) {
                        String node = run.options().stream().filter(id -> run.mapNode(id).map(entry ->
                                entry.kind() == NodeKind.UPGRADE || entry.kind() == NodeKind.REST).orElse(false))
                                .findFirst().orElse(run.options().getFirst());
                        session.vote(node);
                    }
                }
                case EVENT -> {
                    if (run.voteOf(session.room().nickname()).isEmpty()) session.vote(run.options().getFirst());
                }
                case CHOICE -> {
                    if (session.canChoose()) {
                        if (run.choices().isEmpty()) session.skip(); else session.choose(run.choices().getFirst().id());
                    }
                }
                case BATTLE -> {
                    if (!session.canAct()) return;
                    var me = battle.players().stream().filter(player -> player.nickname().equals(battle.nickname())).findFirst().orElseThrow();
                    var card = battle.hand().stream().filter(entry -> entry.card().cost() <= me.energy()
                            && (entry.kind() != CardKind.URA || me.hp() > 2)).findFirst();
                    if (card.isEmpty()) session.endTurn();
                    else {
                        session.playCard(card.get().id());
                        if (session.targetSelection().isPresent()) {
                            String target = battle.players().stream().filter(player -> player.state().equals("ALIVE"))
                                    .min(Comparator.comparingInt(player -> player.hp())).orElseThrow().nickname();
                            session.chooseTarget(target);
                        }
                    }
                }
                default -> {}
            }
        }
    }

    public static void main(String[] args) throws Exception {
        var server = new GameServer(0, ignored -> {});
        server.start();
        var peers = new ArrayList<Peer>();
        try {
            peers.add(new Peer(0, server.getPort()));
            peers.add(new Peer(1, server.getPort()));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
            while (System.nanoTime() < deadline && peers.stream().anyMatch(peer -> peer.session.screen() != ScreenState.RESULT)) {
                Event event = events.poll(20, TimeUnit.MILLISECONDS);
                if (event != null) {
                    event.peer().accept(event.message());
                    while ((event = events.poll()) != null) event.peer().accept(event.message());
                }
                boolean joined = peers.stream().allMatch(peer -> peer.session.room().players().size() == 2);
                for (var peer : peers) peer.act(joined);
            }
            for (var peer : peers) {
                if (!peer.screens.containsAll(Set.of(ScreenState.MAP, ScreenState.BATTLE, ScreenState.CHOICE, ScreenState.RESULT)))
                    throw new AssertionError("화면 흐름 미완료: " + peer.screens + " phase=" + peer.session.run().phase());
                System.out.println(peer.session.room().nickname() + " " + peer.screens + " " + peer.session.run().phase()
                        + " floor=" + peer.session.run().floor() + " rounds=" + peer.session.run().totalRounds() + " rejects=" + peer.rejects);
            }
            if (!peers.get(0).session.run().phase().equals(peers.get(1).session.run().phase())
                    || !peers.get(0).session.run().path().equals(peers.get(1).session.run().path()))
                throw new AssertionError("두 클라이언트 결과 불일치");
            System.out.println("PASS: two window sessions completed the same run over real TCP");
        } finally {
            peers.forEach(Peer::close);
            server.stop();
        }
    }
}
