package chiikawa.server;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.model.Character;
import chiikawa.common.protocol.*;
import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 실제 TCP에서 1~3명에게 같은 최종 통계가 같은 순서로 도착한다. */
@Timeout(20)
class StatsIntegrationTest {
    GameServer server;
    final List<Peer> peers = new ArrayList<>();
    final MessageCodec codec = new MessageCodec();
    final class Peer implements AutoCloseable {
        final Socket socket;
        final BufferedReader reader;
        final PrintWriter writer;
        List<BattleEntries.HandCard> hand = List.of();
        Peer() throws Exception {
            socket = new Socket("localhost", server.getPort()); socket.setSoTimeout(3000);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
        }
        void send(Message m) { writer.println(codec.encode(m)); }
        Message read() throws Exception {
            var message = codec.decode(Objects.requireNonNull(reader.readLine()));
            if (message.type() == MessageType.HAND) hand = BattleEntries.HandCard.decodeList(message.field(Message.CARDS).orElseThrow());
            return message;
        }
        Message expect(MessageType type) throws Exception { var m = read(); assertEquals(type, m.type()); return m; }
        Message until(MessageType type) throws Exception {
            for (int i = 0; i < 30; i++) { var m = read(); if (m.type() == type) return m; }
            throw new AssertionError("응답 없음: " + type);
        }
        public void close() throws Exception { socket.close(); }
    }
    @BeforeEach void start() throws Exception { server = new GameServer(0, s -> {}); server.start(); }
    @AfterEach void stop() throws Exception { for (var p : peers) p.close(); server.stop(); }
    void join(int count) throws Exception {
        for (int i = 0; i < count; i++) {
            var p = new Peer(); peers.add(p); p.send(Message.hello("p" + i)); p.expect(MessageType.WELCOME);
            for (var peer : peers) peer.expect(MessageType.ROOM_STATE);
        }
        for (int i = 0; i < count; i++) {
            peers.get(i).send(Message.select(List.of(Character.USAGI, Character.CHIIKAWA, Character.HACHIWARE).get(i)));
            for (var p : peers) p.expect(MessageType.ROOM_STATE);
        }
    }
    Message openBattle() throws Exception {
        for (int i = 0; i < peers.size(); i++) {
            peers.get(i).send(Message.ready());
            for (var p : peers) p.expect(MessageType.ROOM_STATE);
        }
        peers.getFirst().send(Message.start());
        for (var p : peers) p.expect(MessageType.ROOM_STATE);
        for (var p : peers) { p.expect(MessageType.GAME_START); p.expect(MessageType.RUN_MAP); p.expect(MessageType.RUN_STATE); }
        for (int i = 0; i < peers.size(); i++) {
            peers.get(i).send(Message.vote("1-1"));
            if (i < peers.size() - 1) for (var p : peers) p.expect(MessageType.RUN_STATE);
        }
        Message state = null;
        for (var p : peers) { state = p.until(MessageType.BATTLE_STATE); p.expect(MessageType.RUN_STATE); }
        return state;
    }
    Peer turn(Message state) { return peers.get(Integer.parseInt(state.field(Message.TURN).orElseThrow().substring(1))); }
    Message update() throws Exception {
        Message state = null;
        for (var p : peers) state = p.until(MessageType.BATTLE_STATE);
        return state;
    }
    ResultStats defeat(Message state) throws Exception {
        for (int i = 0; i < 100 && state.field(Message.RESULT).orElseThrow().equals("ONGOING"); i++) {
            turn(state).send(Message.endTurn()); state = update();
        }
        assertEquals("DEFEAT", state.field(Message.RESULT).orElseThrow());
        ResultStats first = null;
        for (var p : peers) {
            p.expect(MessageType.BATTLE_END);
            var stats = ResultStats.fromMessage(p.expect(MessageType.RUN_STATS));
            assertEquals("DEFEAT", p.expect(MessageType.RUN_STATE).field(Message.PHASE).orElseThrow());
            if (first == null) first = stats; else assertEquals(first, stats);
        }
        return first;
    }
    @ParameterizedTest @ValueSource(ints = {1, 2, 3})
    void finalStatsArriveBeforeFinalStateAndRematchResets(int count) throws Exception {
        join(count); var state = openBattle();
        var actor = turn(state);
        // 시작 손패에는 1기력 공격이 반드시 있다. 실제 사용 뒤 첫 판 카드 수가 1이다.
        var card = actor.hand.stream().filter(c -> c.kind().target() == chiikawa.common.model.TargetKind.MONSTER).findFirst().orElseThrow();
        actor.send(Message.play(card.id())); state = update();
        var first = defeat(state);
        assertEquals(1, first.players().getFirst().cards()); assertTrue(first.players().getFirst().damage() > 0);
        for (int i = 0; i < count; i++) {
            peers.get(i).send(Message.rematch());
            for (var p : peers) p.expect(i == count - 1 ? MessageType.ROOM_STATE : MessageType.REMATCH_STATE);
        }
        var second = defeat(openBattle());
        for (var row : second.players()) {
            assertEquals(0, row.cards()); assertEquals(0, row.damage()); assertEquals(1, row.downs());
        }
        assertEquals(0, second.damageLeader());
    }
}
