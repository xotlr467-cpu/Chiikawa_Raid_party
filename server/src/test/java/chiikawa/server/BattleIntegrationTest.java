package chiikawa.server;

import chiikawa.common.protocol.BattleEntries;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageCodec;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.model.TargetKind;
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
import org.junit.jupiter.api.RepeatedTest;
import chiikawa.common.model.EffectKind;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
        Message read() throws Exception {
            String line = input.readLine();
            assertNotNull(line, "응답 전에 연결이 종료되었습니다");
            return codec.decode(line);
        }
        Message read(MessageType expected) throws Exception {
            Message message = read();
            assertEquals(expected, message.type(), message.toString());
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
        peer.send("HELLO version=10|nickname=" + nickname);
        assertEquals(nickname, peer.read(MessageType.WELCOME).field(Message.NICKNAME).orElseThrow());
        for (Peer joined : peers) { joined.read(MessageType.ROOM_STATE); }
        return peer;
    }
    /** 004: 게임이 시작되면 지도와 투표가 오고, 모두 1-1(1층 첫 칸, 일반 전투)에 투표하면 전투가 열린다. */
    private void openFirstBattle() throws Exception {
        for (Peer peer : peers) {
            peer.read(MessageType.RUN_MAP);
            assertEquals("VOTE", peer.read(MessageType.RUN_STATE).field(Message.PHASE).orElseThrow());
        }
        for (int i = 0; i < peers.size(); i++) {
            peers.get(i).send("VOTE node=1-1");
            if (i < peers.size() - 1) {
                for (Peer peer : peers) { peer.read(MessageType.RUN_STATE); }
            }
        }
        for (Peer peer : peers) { assertEquals("1-1", peer.read(MessageType.RUN_LOG).field(Message.TARGET).orElseThrow()); }
    }

    private void readBattlePhase() throws Exception {
        for (Peer peer : peers) { assertEquals("BATTLE", peer.read(MessageType.RUN_STATE).field(Message.PHASE).orElseThrow()); }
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
            assertEquals("WAITING", peer.read(MessageType.ROOM_STATE).field(Message.PHASE).orElseThrow());
        }
        first.send("START");
        for (Peer peer : peers) {
            assertEquals("IN_GAME", peer.read(MessageType.ROOM_STATE).field(Message.PHASE).orElseThrow());
            assertEquals("ts:USAGI:READY,jy:CHIIKAWA:READY",
                    peer.read(MessageType.GAME_START).field(Message.PLAYERS).orElseThrow());
        }
        openFirstBattle();
        assertEquals(5, handSize(first.read(MessageType.HAND)));
        Message initial = first.read(MessageType.BATTLE_STATE);
        assertEquals(initial, second.read(MessageType.BATTLE_STATE)); // P2에게 손패가 새지 않는다.
        readBattlePhase();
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

    private record Opening(List<BattleEntries.HandCard> hand, Message state) {}

    private Opening readyAll() throws Exception {
        for (int i = 0; i < peers.size(); i++) {
            peers.get(i).send("READY");
            for (Peer peer : peers) { peer.read(MessageType.ROOM_STATE); }
        }
        peers.getFirst().send("START");
        for (Peer peer : peers) { peer.read(MessageType.ROOM_STATE); }
        for (Peer peer : peers) { peer.read(MessageType.GAME_START); }
        openFirstBattle();
        var hand = BattleEntries.HandCard.decodeList(peers.getFirst().read(MessageType.HAND).field(Message.CARDS).orElseThrow());
        Message state = peers.getFirst().read(MessageType.BATTLE_STATE);
        for (int i = 1; i < peers.size(); i++) { assertEquals(state, peers.get(i).read(MessageType.BATTLE_STATE)); }
        readBattlePhase();
        return new Opening(hand, state);
    }

    @Test void soloCardSendsLogThenReducedPrivateHandThenEnergySnapshot() throws Exception {
        Peer solo = join("jy");
        select(solo, "USAGI");
        Opening opening = readyAll();
        assertEquals(5, opening.hand().size());
        var card = opening.hand().stream().filter(value -> value.kind().cost() > 0).findFirst().orElseThrow();
        solo.send("PLAY card=" + card.id());
        Message log = solo.read(MessageType.BATTLE_LOG);
        assertEquals("jy", log.field(Message.ACTOR).orElseThrow());
        assertEquals(card.kind().name(), log.field(Message.ACTION).orElseThrow());
        var remaining = BattleEntries.HandCard.decodeList(solo.read(MessageType.HAND).field(Message.CARDS).orElseThrow());
        assertEquals(opening.hand().stream().filter(value -> !value.id().equals(card.id())).toList(), remaining);
        Message state = solo.read(MessageType.BATTLE_STATE);
        var player = BattleEntries.BattlePlayerEntry.decodeList(state.field(Message.PLAYERS).orElseThrow()).getFirst();
        assertEquals(3 - card.kind().cost(), player.energy());
        assertEquals(4, player.handSize());
        assertEquals(1, player.discardSize());
        assertEquals("jy", state.field(Message.TURN).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3})
    void cardNumbersMatchOnAllSocketsAndFortyInvalidRequestsPreserveState(int count) throws Exception {
        Peer first = join("jy");
        Peer second = join("ts");
        if (count == 3) { join("guest"); }
        select(first, "CHIIKAWA"); select(second, "USAGI");
        if (count == 3) { select(peers.get(2), "HACHIWARE"); }
        Opening opening = readyAll();
        assertEquals(5, opening.hand().size());
        first.send("PLAY");
        assertEquals("BAD_FORMAT", first.read(MessageType.REJECT).field(Message.CODE).orElseThrow());
        List<BattleEntries.HandCard> hand = opening.hand();
        Message current = opening.state();
        int energy = 3;
        String usedId = null;
        // 치이카와의 시작 손패는 모두 양의 비용이며 합계가 5 이상이다.
        // 사용 가능한 카드를 소모해도 남은 카드가 있어 기력 부족을 항상 재현할 수 있다.
        while (true) {
            final int available = energy;
            var affordable = hand.stream().filter(card -> card.kind().cost() <= available).findFirst();
            if (affordable.isEmpty()) { break; }
            var card = affordable.orElseThrow();
            first.send("PLAY card=" + card.id() + (card.kind().target() == TargetKind.ALLY ? "|target=jy" : ""));
            Message log = first.read(MessageType.BATTLE_LOG);
            for (int i = 1; i < peers.size(); i++) { assertEquals(log, peers.get(i).read(MessageType.BATTLE_LOG)); }
            assertEquals(card.kind().name(), log.field(Message.ACTION).orElseThrow());
            hand = BattleEntries.HandCard.decodeList(first.read(MessageType.HAND).field(Message.CARDS).orElseThrow());
            current = first.read(MessageType.BATTLE_STATE);
            for (int i = 1; i < peers.size(); i++) { assertEquals(current, peers.get(i).read(MessageType.BATTLE_STATE)); }
            energy -= card.kind().cost();
            usedId = card.id();
            assertEquals(energy, BattleEntries.BattlePlayerEntry.decodeList(current.field(Message.PLAYERS).orElseThrow()).getFirst().energy());
        }
        assertFalse(hand.isEmpty());
        String unavailable = hand.getFirst().id();
        assertNotNull(usedId);
        for (int i = 0; i < 20; i++) {
            first.send("PLAY card=" + unavailable);
            assertEquals("NOT_ENOUGH_ENERGY", first.read(MessageType.REJECT).field(Message.CODE).orElseThrow());
            first.send("PLAY card=" + usedId);
            assertEquals("CARD_NOT_IN_HAND", first.read(MessageType.REJECT).field(Message.CODE).orElseThrow());
        }
        // 응답 순서에 여분 알림이 없고, 다음 정상 종료에서 확인한 값도 그대로여야 한다.
        var beforePlayers = BattleEntries.BattlePlayerEntry.decodeList(current.field(Message.PLAYERS).orElseThrow());
        var before = beforePlayers.getFirst();
        first.send("END_TURN");
        assertEquals(0, handSize(first.read(MessageType.HAND)));
        Message next = first.read(MessageType.BATTLE_STATE);
        assertEquals(5, handSize(second.read(MessageType.HAND)));
        assertEquals(next, second.read(MessageType.BATTLE_STATE));
        for (int i = 2; i < peers.size(); i++) { assertEquals(next, peers.get(i).read(MessageType.BATTLE_STATE)); }
        var afterPlayers = BattleEntries.BattlePlayerEntry.decodeList(next.field(Message.PLAYERS).orElseThrow());
        var after = afterPlayers.getFirst();
        assertEquals(new BattleEntries.BattlePlayerEntry(before.nickname(), before.character(), before.hp(), before.maxHp(),
                before.shield(), before.buff(), 0, 0, before.deckSize(), before.discardSize() + before.handSize(), before.state()), after);
        assertEquals(current.field(Message.MONSTER), next.field(Message.MONSTER));
        var beforeSecond = beforePlayers.get(1);
        assertEquals(new BattleEntries.BattlePlayerEntry(beforeSecond.nickname(), beforeSecond.character(), beforeSecond.hp(),
                beforeSecond.maxHp(), beforeSecond.shield(), beforeSecond.buff(), 3, 5, beforeSecond.deckSize() - 5,
                beforeSecond.discardSize(), beforeSecond.state()), afterPlayers.get(1));
        for (int i = 2; i < peers.size(); i++) { assertEquals(beforePlayers.get(i), afterPlayers.get(i)); }
        assertEquals("ts", next.field(Message.TURN).orElseThrow());
    }

    private record Update(List<Message> logs, Message hand, Message state, Message end) {}

    private Update update(Peer peer) throws Exception {
        List<Message> logs = new ArrayList<>();
        Message hand = null;
        for (int i = 0; i < 30; i++) {
            Message message = peer.read();
            switch (message.type()) {
                case BATTLE_LOG -> {
                    assertNull(hand, "기록은 손패보다 먼저 온다");
                    logs.add(message);
                }
                case HAND -> {
                    assertNull(hand, "한 요청에서 한 사람에게 손패를 중복 전송하지 않는다");
                    hand = message;
                }
                case BATTLE_STATE -> {
                    Message end = null;
                    if (!message.field(Message.RESULT).orElseThrow().equals("ONGOING")) {
                        end = peer.read(MessageType.BATTLE_END);
                        assertEquals(message.field(Message.RESULT), end.field(Message.RESULT));
                        assertEquals("", message.field(Message.TURN).orElseThrow());
                        assertEquals("0", message.field(Message.TIME_LEFT_MS).orElseThrow());
                        if (end.field(Message.RESULT).orElseThrow().equals("DEFEAT")) {
                            // 004: 전원이 쓰러지면 판도 끝난다
                            chiikawa.common.protocol.ResultStats.fromMessage(peer.read(MessageType.RUN_STATS));
                            assertEquals("DEFEAT", peer.read(MessageType.RUN_STATE).field(Message.PHASE).orElseThrow());
                        }
                    }
                    return new Update(List.copyOf(logs), hand, message, end);
                }
                default -> fail("예상하지 않은 전투 응답: " + message);
            }
        }
        throw new AssertionError("상태 응답 없이 전투 메시지가 너무 많이 왔습니다");
    }

    @Test void soloDefeatRejectsTwentyPlaysAndTwentyTurnEndsAfterFinalState() throws Exception {
        Peer solo = join("jy"); select(solo, "USAGI");
        Opening opening = readyAll();
        Update last = null;
        for (int i = 0; i < 50; i++) {
            solo.send("END_TURN"); last = update(solo);
            if (last.end() != null) { break; }
        }
        assertNotNull(last.end(), "종료 요청만 반복해도 전투가 끝나야 한다");
        assertEquals("DEFEAT", last.end().field(Message.RESULT).orElseThrow());
        assertEquals("DOWN", BattleEntries.BattlePlayerEntry.decodeList(last.state().field(Message.PLAYERS).orElseThrow()).getFirst().state());
        for (int i = 0; i < 20; i++) {
            for (String command : List.of("PLAY card=" + opening.hand().getFirst().id(), "END_TURN")) {
                solo.send(command);
                Message rejection = solo.read(MessageType.REJECT);
                assertEquals("NOT_IN_BATTLE", rejection.field(Message.CODE).orElseThrow());
            }
        }
        // 여분 상태 알림 없이 퇴장할 수 있어야 한다.
        solo.send("LEAVE");
        assertNull(solo.input.readLine());
    }

    @Test void soloAttacksCanFinishWithVictoryAndFinalMonsterHpIsZero() throws Exception {
        Peer solo = join("jy"); select(solo, "USAGI");
        Opening opening = readyAll();
        Message state = opening.state();
        List<BattleEntries.HandCard> hand = opening.hand();
        Update last = null;
        for (int i = 0; i < 150; i++) {
            int energy = BattleEntries.BattlePlayerEntry.decodeList(state.field(Message.PLAYERS).orElseThrow()).getFirst().energy();
            var playable = hand.stream().filter(card -> card.kind() == chiikawa.common.model.CardKind.URA).findFirst();
            if (playable.isEmpty()) {
                playable = hand.stream().filter(card -> card.kind().cost() <= energy
                        && card.kind().effects().stream().anyMatch(effect -> effect.kind() == EffectKind.DAMAGE)).findFirst();
            }
            solo.send(playable.isPresent() ? "PLAY card=" + playable.orElseThrow().id() : "END_TURN");
            last = update(solo); state = last.state();
            if (last.hand() != null) { hand = BattleEntries.HandCard.decodeList(last.hand().field(Message.CARDS).orElseThrow()); }
            if (last.end() != null) { break; }
        }
        assertNotNull(last.end());
        assertEquals("VICTORY", last.end().field(Message.RESULT).orElseThrow());
        assertEquals(0, BattleEntries.MonsterEntry.decode(state.field(Message.MONSTER).orElseThrow()).hp());
    }

    @RepeatedTest(10)
    void secondPlayerDisconnectsOnOwnTurnAndSurvivorsCanFinishWithoutRejoining() throws Exception {
        Peer first = join("p1"); Peer second = join("p2"); Peer third = join("p3");
        select(first, "USAGI"); select(second, "CHIIKAWA"); select(third, "HACHIWARE");
        readyAll(); first.send("END_TURN");
        Update firstTurn = update(first);
        assertEquals(firstTurn.state(), update(second).state());
        assertEquals(firstTurn.state(), update(third).state());
        assertEquals("p2", firstTurn.state().field(Message.TURN).orElseThrow());
        second.close();
        Message room = first.read(MessageType.ROOM_STATE);
        assertEquals(room, third.read(MessageType.ROOM_STATE));
        assertFalse(room.field(Message.PLAYERS).orElseThrow().contains("p2:"));
        Update current = update(first);
        Update other = update(third);
        assertEquals(current.logs(), other.logs()); assertEquals(current.state(), other.state());
        assertTrue(current.logs().stream().anyMatch(log -> log.field(Message.ACTOR).orElse("").equals("p2")
                && log.field(Message.ACTION).orElse("").equals("LEFT")));
        assertEquals("p3", current.state().field(Message.TURN).orElseThrow());
        assertEquals("LEFT", BattleEntries.BattlePlayerEntry.decodeList(current.state().field(Message.PLAYERS).orElseThrow()).get(1).state());
        boolean firstReturned = false;
        for (int i = 0; i < 100 && current.end() == null; i++) {
            String turn = current.state().field(Message.TURN).orElseThrow();
            assertNotEquals("p2", turn);
            assertTrue(turn.equals("p1") || turn.equals("p3"));
            firstReturned |= turn.equals("p1");
            (turn.equals("p1") ? first : third).send("END_TURN");
            current = update(first); other = update(third);
            assertEquals(current.logs(), other.logs()); assertEquals(current.state(), other.state());
            assertEquals(current.end(), other.end());
            assertEquals("LEFT", BattleEntries.BattlePlayerEntry.decodeList(current.state().field(Message.PLAYERS).orElseThrow()).get(1).state());
        }
        assertTrue(firstReturned);
        assertNotNull(current.end(), "남은 연결 그대로 전투를 끝까지 진행해야 한다");
        assertEquals("DEFEAT", current.end().field(Message.RESULT).orElseThrow());
    }
}
