import chiikawa.client.window.ScreenState;
import chiikawa.server.GameServer;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** TCP -> GameSession measurement, excluding JavaFX paint and human interaction. */
public final class VoteSyncProbe {
    static void receiveUntil(BooleanSupplier done, long deadline) throws Exception {
        while (!done.getAsBoolean() && System.nanoTime() < deadline) {
            var event = WindowRunSmoke.events.poll(10, TimeUnit.MILLISECONDS);
            if (event != null) event.peer().accept(event.message());
        }
        if (!done.getAsBoolean()) throw new AssertionError("동기화 마감 초과");
    }

    public static void main(String[] args) throws Exception {
        var server = new GameServer(0, ignored -> {});
        server.start();
        var peers = new ArrayList<WindowRunSmoke.Peer>();
        try {
            peers.add(new WindowRunSmoke.Peer(0, server.getPort()));
            peers.add(new WindowRunSmoke.Peer(1, server.getPort()));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (peers.stream().anyMatch(peer -> peer.session.screen() != ScreenState.MAP)
                    && System.nanoTime() < deadline) {
                var event = WindowRunSmoke.events.poll(10, TimeUnit.MILLISECONDS);
                if (event != null) event.peer().accept(event.message());
                boolean joined = peers.stream().allMatch(peer -> peer.session.room().players().size() == 2);
                for (var peer : peers) if (peer.session.screen() == ScreenState.LOBBY) peer.act(joined);
            }
            if (peers.stream().anyMatch(peer -> peer.session.screen() != ScreenState.MAP))
                throw new AssertionError("지도 화면 진입 실패");
            if (!peers.get(0).session.run().nodes().equals(peers.get(1).session.run().nodes())
                    || !peers.get(0).session.run().edges().equals(peers.get(1).session.run().edges()))
                throw new AssertionError("지도 불일치");
            var samples = new ArrayList<Double>();
            String nickname = peers.get(0).session.room().nickname();
            var options = peers.get(0).session.run().options();
            for (int i = 0; i < 20; i++) {
                String node = options.get(i % 2);
                long start = System.nanoTime();
                peers.get(0).session.vote(node);
                receiveUntil(() -> peers.stream().allMatch(peer -> peer.session.run().voteOf(nickname).orElse("").equals(node)),
                        start + TimeUnit.SECONDS.toNanos(1));
                double millis = (System.nanoTime() - start) / 1_000_000.0;
                if (millis > 1000) throw new AssertionError("1초 초과: " + millis);
                samples.add(millis);
            }
            System.out.println("PASS: 20 changed votes reached both GameSessions within 1000 ms");
            System.out.printf(Locale.ROOT, "min=%.3f ms, mean=%.3f ms, max=%.3f ms%n",
                    Collections.min(samples), samples.stream().mapToDouble(Double::doubleValue).average().orElseThrow(), Collections.max(samples));
            System.out.println("samples_ms=" + samples);
            System.out.println("Scope: localhost TCP + GameSession only; JavaFX rendering not measured");
        } finally {
            peers.forEach(WindowRunSmoke.Peer::close);
            server.stop();
        }
    }
}
