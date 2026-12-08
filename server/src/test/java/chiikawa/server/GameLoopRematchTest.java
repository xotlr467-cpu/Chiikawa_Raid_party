package chiikawa.server;

import chiikawa.common.model.Character;
import chiikawa.common.protocol.*;
import chiikawa.server.GameLoopTest.FakeConnection;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GameLoopRematchTest {
    FakeTurnTimer timer;
    final GameLoop loop=new GameLoop(ignored->{},callback->{timer=new FakeTurnTimer(callback);return timer;},new Random(7));
    final List<FakeConnection> peers=new ArrayList<>();

    void start(int count) {
        for(int i=0;i<count;i++) {
            var peer=new FakeConnection(); peers.add(peer);
            loop.handleMessage(peer,Message.hello("p"+i));
            loop.handleMessage(peer,Message.select(Character.values()[i]));
        }
        peers.forEach(peer->loop.handleMessage(peer,Message.ready()));
        loop.handleMessage(peers.getFirst(),Message.start());
    }
    Message last(FakeConnection peer,MessageType type) {
        return peer.sent.reversed().stream().filter(message->message.type()==type).findFirst().orElseThrow();
    }
    String phase() {return last(peers.getFirst(),MessageType.RUN_STATE).field(Message.PHASE).orElseThrow();}
    void finish() {
        for(int step=0;step<5000;step++) {
            if(Set.of("VICTORY","DEFEAT").contains(phase())) return;
            var state=last(peers.getFirst(),MessageType.RUN_STATE);
            switch(phase()) {
                case "VOTE", "EVENT" -> {
                    var id=state.field(Message.OPTIONS).orElseThrow().split(",")[0];
                    peers.forEach(peer->loop.handleMessage(peer,Message.vote(id)));
                }
                case "BATTLE" -> {
                    var turn=last(peers.getFirst(),MessageType.BATTLE_STATE).field(Message.TURN).orElseThrow();
                    loop.handleMessage(peers.get(Integer.parseInt(turn.substring(1))),Message.endTurn());
                }
                default -> peers.forEach(peer->loop.handleMessage(peer,Message.choose(Message.SKIP)));
            }
        }
        fail("판 종료 실패");
    }
    void assertLobby(FakeConnection peer,int count) {
        var room=last(peer,MessageType.ROOM_STATE);
        assertEquals("WAITING",room.field(Message.PHASE).orElseThrow());
        var entries=PlayerEntry.decodeList(room.field(Message.PLAYERS).orElseThrow());
        assertEquals(count,entries.size()); assertTrue(entries.stream().noneMatch(PlayerEntry::ready));
    }

    @Test void oneTwoAndThreePeersNeedUnanimityAndCanStartAgain() {
        for(int count=1;count<=3;count++) {
            var test=new GameLoopRematchTest(); test.start(count); test.finish();
            for(int i=0;i<count;i++) {
                test.loop.handleMessage(test.peers.get(i),Message.rematch());
                if(i<count-1) {
                    assertEquals("IN_GAME",test.last(test.peers.getFirst(),MessageType.ROOM_STATE).field(Message.PHASE).orElseThrow());
                    assertEquals(count-i-1,RunEntries.decodeIds(test.last(test.peers.getFirst(),MessageType.REMATCH_STATE).field(Message.WAITING).orElseThrow()).size());
                }
            }
            for(var peer:test.peers) test.assertLobby(peer,count);
            test.peers.forEach(peer->test.loop.handleMessage(peer,Message.ready()));
            // 012: 준비만으로는 다시 시작하지 않고, 같은 방장의 START로 시작한다.
            assertEquals("WAITING",test.last(test.peers.getFirst(),MessageType.ROOM_STATE).field(Message.PHASE).orElseThrow());
            assertEquals("p0",test.last(test.peers.getFirst(),MessageType.ROOM_STATE).field(Message.LEADER).orElseThrow());
            if(count>1) {
                test.loop.handleMessage(test.peers.getLast(),Message.start());
                assertEquals("NOT_LEADER",test.peers.getLast().last().field(Message.CODE).orElseThrow());
            }
            test.loop.handleMessage(test.peers.getFirst(),Message.start());
            assertEquals("VOTE",test.phase());
            assertEquals("START",test.last(test.peers.getFirst(),MessageType.RUN_STATE).field(Message.NODE).orElseThrow());
        }
    }
    @Test void rejectsOutsideResultAndDuplicateDoesNotCountTwice() {
        var stranger=new FakeConnection(); loop.handleMessage(stranger,Message.rematch());
        assertEquals("NOT_JOINED",stranger.last().field(Message.CODE).orElseThrow());
        start(2); loop.handleMessage(peers.getFirst(),Message.rematch());
        assertEquals("NOT_FINISHED",peers.getFirst().last().field(Message.CODE).orElseThrow());
        finish(); loop.handleMessage(peers.getFirst(),Message.rematch()); loop.handleMessage(peers.getFirst(),Message.rematch());
        assertEquals("p1",last(peers.getFirst(),MessageType.REMATCH_STATE).field(Message.WAITING).orElseThrow());
    }
    @Test void unreadyPeerDisconnectAllowsRemainingConsentButNoConsentKeepsResult() {
        start(3); finish();
        loop.handleDisconnect(peers.get(2));
        assertEquals("IN_GAME",last(peers.getFirst(),MessageType.ROOM_STATE).field(Message.PHASE).orElseThrow());
        loop.handleMessage(peers.getFirst(),Message.rematch());
        loop.handleDisconnect(peers.get(1)); assertLobby(peers.getFirst(),1);
    }
    @Test void leaderLeavingResultPassesLeaderToNextEarliestForRematch() {
        start(3); finish();
        loop.handleMessage(peers.getFirst(),Message.leave());
        loop.handleMessage(peers.get(1),Message.rematch()); loop.handleMessage(peers.get(2),Message.rematch());
        assertLobby(peers.get(1),2);
        assertEquals("p1",last(peers.get(2),MessageType.ROOM_STATE).field(Message.LEADER).orElseThrow());
        loop.handleMessage(peers.get(1),Message.ready()); loop.handleMessage(peers.get(2),Message.ready());
        loop.handleMessage(peers.get(2),Message.start());
        assertEquals("NOT_LEADER",peers.get(2).last().field(Message.CODE).orElseThrow());
        loop.handleMessage(peers.get(1),Message.start());
        assertEquals("p1:HACHIWARE:READY,p2:USAGI:READY",last(peers.get(2),MessageType.GAME_START).field(Message.PLAYERS).orElseThrow());
    }
    @Test void oldTimerTokenCannotExpireNewRun() {
        start(1); long old=timer.scheduledTurnSeq(); finish();
        loop.handleMessage(peers.getFirst(),Message.rematch());
        loop.handleMessage(peers.getFirst(),Message.ready());
        loop.handleMessage(peers.getFirst(),Message.start());
        long current=timer.scheduledTurnSeq(); assertNotEquals(old,current);
        int before=peers.getFirst().sent.size();
        loop.handleTimeout(old);
        assertEquals(before,peers.getFirst().sent.size()); assertEquals("VOTE",phase());
        loop.handleTimeout(current); assertEquals("BATTLE",phase());
    }

    @Test void consentingPlayerLeavingDoesNotConsentForSomeoneElse() {
        start(2); finish();
        loop.handleMessage(peers.getFirst(),Message.rematch());
        loop.handleMessage(peers.getFirst(),Message.leave());
        assertTrue(peers.getFirst().closed);
        assertEquals("IN_GAME",last(peers.get(1),MessageType.ROOM_STATE).field(Message.PHASE).orElseThrow());
        assertEquals("",last(peers.get(1),MessageType.REMATCH_STATE).field(Message.READY).orElseThrow());
        loop.handleMessage(peers.get(1),Message.rematch()); assertLobby(peers.get(1),1);
        loop.handleMessage(peers.get(1),Message.rematch());
        assertEquals("NOT_FINISHED",peers.get(1).last().field(Message.CODE).orElseThrow());
    }

    @Test void versionTwoIsRejectedBeforeJoining() {
        var peer=new FakeConnection();
        loop.handleMessage(peer,new Message(MessageType.HELLO,Map.of(Message.VERSION,"2",Message.NICKNAME,"old")));
        assertEquals("VERSION_MISMATCH",peer.last().field(Message.CODE).orElseThrow());
        assertTrue(peer.closed);
    }
}
