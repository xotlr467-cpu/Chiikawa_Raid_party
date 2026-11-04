package chiikawa.server;

import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageType;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import static org.junit.jupiter.api.Assertions.*;

/** 전투 통신 규약만을 기준으로 실제 서버·소켓에서 턴 순서와 거절을 확인한다. */
@Timeout(10)
class BattleIntegrationTest {
    private final MessageCodec codec = new MessageCodec();
    private final List<Peer> peers = new ArrayList<>();
    private GameServer server;

    private final class Peer implements AutoCloseable {
        final Socket socket;
        final BufferedReader input;
        final PrintWriter output;
        Peer() throws Exception {
            socket = new Socket("localhost", server.getPort());
            socket.setSoTimeout(2000);
            input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            output = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
        }
        void send(String line) { output.println(line); }
        Message read(MessageType expected) throws Exception {
            String line = input.readLine();
            assertNotNull(line, "응답 전에 연결이 종료되었습니다");
            Message message = codec.decode(line);
            assertEquals(expected, message.type(), line);
            return message;
        }
        public void close() throws Exception { socket.close(); }
    }

    @BeforeEach void start() throws Exception {
        server = new GameServer(0, line -> {});
        server.start();
    }
    @AfterEach void stop() throws Exception {
        for (Peer peer : peers) { peer.close(); }
        server.stop();
    }
    private Peer join(String nickname) throws Exception {
        Peer peer = new Peer();
        peers.add(peer);
        peer.send("HELLO version=1|nickname=" + nickname);
        assertEquals(nickname, peer.read(MessageType.WELCOME).field(Message.NICKNAME).orElseThrow());
        for (Peer joined : peers) { joined.read(MessageType.ROOM_STATE); }
        return peer;
    }
    private void select(Peer peer, String character) throws Exception {
        peer.send("SELECT character=" + character);
        for (Peer joined : peers) { joined.read(MessageType.ROOM_STATE); }
    }

    @Test void twoPlayersReceivePrivateHandsAndIdenticalTurnsAcrossTwentyRejectedRequests() throws Exception {
        Peer first = join("ts");
        Peer second = join("jy");
        first.send("END_TURN");
        Message beforeStart = first.read(MessageType.REJECT);
        assertEquals("NOT_IN_BATTLE", beforeStart.field(Message.CODE).orElseThrow());
        select(first, "USAGI"); // 두 번째 소켓의 다음 메시지가 ROOM_STATE인지도 확인한다.
        select(second, "CHIIKAWA");
        first.send("READY");
        for (Peer peer : peers) {
            assertEquals("WAITING", peer.read(MessageType.ROOM_STATE).field(Message.PHASE).orElseThrow());
        }
        second.send("READY");
        for (Peer peer : peers) {
            assertEquals("IN_GAME", peer.read(MessageType.ROOM_STATE).field(Message.PHASE).orElseThrow());
            assertEquals("ts:USAGI:READY,jy:CHIIKAWA:READY",
                    peer.read(MessageType.GAME_START).field(Message.PLAYERS).orElseThrow());
        }
        assertEquals(5, handSize(first.read(MessageType.HAND)));
        Message initial = first.read(MessageType.BATTLE_STATE);
        assertEquals(initial, second.read(MessageType.BATTLE_STATE)); // P2에게 손패가 새지 않는다.
        assertEquals("1", initial.field(Message.ROUND).orElseThrow());
        assertEquals("ts", initial.field(Message.TURN).orElseThrow());

        for (int i = 0; i < 20; i++) {
            second.send("END_TURN");
            Message rejection = second.read(MessageType.REJECT);
            assertEquals("END_TURN", rejection.field(Message.REQUEST).orElseThrow());
            assertEquals("NOT_YOUR_TURN", rejection.field(Message.CODE).orElseThrow());
        }
        // 거절이 상태 알림을 만들거나 상대 소켓에 전달됐다면 아래의 순서 검증이 실패한다.
        first.send("END_TURN");
        assertEquals(0, handSize(first.read(MessageType.HAND)));
        Message secondTurn = first.read(MessageType.BATTLE_STATE);
        assertEquals(5, handSize(second.read(MessageType.HAND)));
        assertEquals(secondTurn, second.read(MessageType.BATTLE_STATE));
        assertEquals("jy", secondTurn.field(Message.TURN).orElseThrow());
        assertEquals(initial.field(Message.MONSTER), secondTurn.field(Message.MONSTER));
        var before = BattleEntries.BattlePlayerEntry.decodeList(initial.field(Message.PLAYERS).orElseThrow());
        var after = BattleEntries.BattlePlayerEntry.decodeList(secondTurn.field(Message.PLAYERS).orElseThrow());
        assertEquals(before.stream().map(BattleEntries.BattlePlayerEntry::hp).toList(),
                after.stream().map(BattleEntries.BattlePlayerEntry::hp).toList());

        second.send("END_TURN");
        Message monsterLog = first.read(MessageType.BATTLE_LOG);
        assertEquals("@MONSTER", monsterLog.field(Message.ACTOR).orElseThrow());
        assertEquals(monsterLog, second.read(MessageType.BATTLE_LOG));
        assertEquals(5, handSize(first.read(MessageType.HAND)));
        assertEquals(0, handSize(second.read(MessageType.HAND)));
        Message nextRound = first.read(MessageType.BATTLE_STATE);
        assertEquals(nextRound, second.read(MessageType.BATTLE_STATE));
        assertEquals("2", nextRound.field(Message.ROUND).orElseThrow());
        assertEquals("ts", nextRound.field(Message.TURN).orElseThrow());
    }

    private static int handSize(Message hand) {
        return BattleEntries.HandCard.decodeList(hand.field(Message.CARDS).orElseThrow()).size();
    }
}
