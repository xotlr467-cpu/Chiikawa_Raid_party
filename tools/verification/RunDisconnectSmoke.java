import chiikawa.client.window.ScreenState;
import chiikawa.common.model.RunPhase;
import chiikawa.common.protocol.MessageType;
import chiikawa.server.GameServer;
import java.util.*;
import java.util.concurrent.*;

/** Real TCP abrupt disconnects, exercising survivor window sessions without UI input. */
public final class RunDisconnectSmoke {
    enum Scenario { VOTE, TURN, REWARD }

    static void trial(Scenario scenario) throws Exception {
        WindowRunSmoke.events.clear();
        var server = new GameServer(0, ignored -> {});
        server.start();
        var peers = new ArrayList<WindowRunSmoke.Peer>();
        var closed = new HashSet<WindowRunSmoke.Peer>();
        int droppedIndex = scenario == Scenario.REWARD ? 2 : 1;
        String droppedName = "smoke" + droppedIndex;
        boolean voteSent = false, injected = false, sawLeft = false, removedVote = false, removedWaiting = false;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
        try {
            for (int i = 0; i < 3; i++) peers.add(new WindowRunSmoke.Peer(i, server.getPort()));
            while (System.nanoTime() < deadline) {
                var event = WindowRunSmoke.events.poll(10, TimeUnit.MILLISECONDS);
                while (event != null) {
                    if (peers.contains(event.peer()) && !closed.contains(event.peer())) {
                        event.peer().accept(event.message());
                        var run = event.peer().session.run();
                        if (injected && event.message().type() == MessageType.BATTLE_STATE) {
                            var battle = event.peer().session.battle();
                            boolean left = battle.players().stream().anyMatch(player -> player.nickname().equals(droppedName)
                                    && player.state().equals("LEFT"));
                            if (left && battle.turn().equals(droppedName)) throw new AssertionError("끊긴 사람 차례");
                            sawLeft |= left;
                        }
                        if (injected && event.message().type() == MessageType.RUN_STATE) {
                            if (run.phase().orElse(null) == RunPhase.VOTE && run.voteOf(droppedName).isEmpty()) removedVote = true;
                            if (run.phase().orElse(null) == RunPhase.REWARD && !run.waiting().contains(droppedName)) removedWaiting = true;
                        }
                    }
                    event = WindowRunSmoke.events.poll();
                }
                var alive = peers.stream().filter(peer -> !closed.contains(peer)).toList();
                if (injected && alive.stream().allMatch(peer -> peer.session.screen() == ScreenState.RESULT)) break;
                boolean joined = peers.stream().allMatch(peer -> peer.session.room().players().size() == 3);

                if (!injected) {
                    boolean drop = false;
                    if (scenario == Scenario.VOTE && peers.stream().allMatch(peer -> peer.session.screen() == ScreenState.MAP)) {
                        if (!voteSent) {
                            var voter = peers.get(droppedIndex);
                            voter.session.vote(voter.session.run().options().getFirst());
                            voteSent = true;
                        }
                        drop = peers.stream().allMatch(peer -> peer.session.run().voteOf(droppedName).isPresent());
                    } else if (scenario == Scenario.TURN) {
                        drop = peers.stream().allMatch(peer -> peer.session.screen() == ScreenState.BATTLE
                                && peer.session.battle().turn().equals(droppedName));
                    } else if (scenario == Scenario.REWARD) {
                        drop = peers.stream().allMatch(peer -> peer.session.screen() == ScreenState.CHOICE
                                && peer.session.run().phase().orElse(null) == RunPhase.REWARD);
                    }
                    if (drop) {
                        var peer = peers.get(droppedIndex);
                        closed.add(peer);
                        peer.close(); // No LEAVE: the server must observe socket disconnection.
                        injected = true;
                        System.out.println(scenario + ": abruptly closed " + droppedName);
                    }
                }
                for (var peer : alive) {
                    if (closed.contains(peer)) continue;
                    if (!injected && scenario == Scenario.VOTE && peer.session.screen() == ScreenState.MAP) continue;
                    if (!injected && scenario == Scenario.REWARD && peer.session.screen() == ScreenState.CHOICE) continue;
                    if (!injected && scenario == Scenario.TURN && peer == peers.get(droppedIndex)
                            && peer.session.screen() == ScreenState.BATTLE) continue;
                    peer.act(joined);
                }
            }
            var survivors = peers.stream().filter(peer -> !closed.contains(peer)).toList();
            if (!injected || !sawLeft || survivors.stream().anyMatch(peer -> peer.session.screen() != ScreenState.RESULT))
                throw new AssertionError(scenario + ": 흐름 미완료, disconnected=" + injected + ", LEFT=" + sawLeft);
            if (scenario == Scenario.VOTE && !removedVote) throw new AssertionError("끊긴 사람 투표 제거 미확인");
            if (scenario == Scenario.REWARD && !removedWaiting) throw new AssertionError("끊긴 사람 선택 대기 제거 미확인");
            var first = survivors.getFirst().session.run();
            for (var peer : survivors) {
                var run = peer.session.run();
                if (!first.phase().equals(run.phase()) || !first.path().equals(run.path())
                        || first.totalRounds() != run.totalRounds()) throw new AssertionError("생존 클라이언트 결과 불일치");
            }
            System.out.println("PASS " + scenario + ": survivors=2, LEFT=true, result=" + first.phase().orElseThrow()
                    + ", floor=" + first.floor() + ", rounds=" + first.totalRounds());
        } finally {
            peers.forEach(WindowRunSmoke.Peer::close);
            server.stop();
        }
    }

    public static void main(String[] args) throws Exception {
        for (var scenario : Scenario.values()) trial(scenario);
    }
}
