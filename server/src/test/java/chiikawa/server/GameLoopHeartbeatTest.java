package chiikawa.server;

import static org.junit.jupiter.api.Assertions.*;
import chiikawa.common.protocol.*;
import chiikawa.server.battle.Battle;
import chiikawa.server.battle.BattleTestAccess;
import chiikawa.server.run.Run;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GameLoopHeartbeatTest {
    private static Battle battle(GameLoop loop) throws Exception {
        var field = GameLoop.class.getDeclaredField("run"); field.setAccessible(true);
        Run run = (Run) field.get(loop);
        var battleField = Run.class.getDeclaredField("battle"); battleField.setAccessible(true);
        return (Battle) battleField.get(run);
    }
    @ParameterizedTest @ValueSource(strings = {"LOBBY", "VOTE", "BATTLE", "REWARD"})
    void pingLeavesStateTimerLogsAndChatQuotaUntouchedAndDisconnectUsesExistingPath(String phase) throws Exception {
        var game = new GameLoopRematchTest(); game.start(3);
        var a = game.peers.get(0); var b = game.peers.get(1); var c = game.peers.get(2);
        if (phase.equals("LOBBY")) { game.finish();
            game.peers.forEach(p -> game.loop.handleMessage(p, Message.rematch()));
        } else if (!phase.equals("VOTE")) {
            game.peers.forEach(p -> game.loop.handleMessage(p, Message.vote("1-1")));
            if (phase.equals("REWARD")) {
                Battle battle = battle(game.loop);
                String turn = battle.currentTurn().orElseThrow();
                BattleTestAccess.setMonsterHp(battle, 1);
                var current = game.peers.get(Integer.parseInt(turn.substring(1)));
                game.loop.handleMessage(current, Message.play(BattleTestAccess.attackCard(battle, turn)));
                assertEquals("REWARD", game.phase());
            }
        }
        Long timer = game.timer.scheduledTurnSeq();
        var beforeA = List.copyOf(a.sent); var beforeB = List.copyOf(b.sent);
        game.loop.handleMessage(c, Message.ping("17"));
        assertEquals(Message.pong("17"), c.last());
        assertEquals(beforeA, a.sent); assertEquals(beforeB, b.sent);
        assertEquals(timer, game.timer.scheduledTurnSeq());
        game.loop.handleMessage(c, Message.chat("first"));
        assertEquals(Message.chatMessage("p2", "first"), b.last());
        game.loop.handleMessage(c, Message.ping("18"));
        game.loop.handleMessage(c, Message.chat("second"));
        assertEquals("CHAT_TOO_FAST", c.last().fields().get(Message.CODE));
        a.clear(); b.clear(); game.loop.handleDisconnect(c);
        assertEquals(MessageType.ROOM_STATE, a.sent.getFirst().type());
        assertFalse(a.sent.getFirst().fields().get(Message.PLAYERS).contains("p2"));
        if (phase.equals("BATTLE")) assertTrue(a.sent.stream().anyMatch(m ->
                m.type() == MessageType.BATTLE_LOG && "LEFT".equals(m.fields().get(Message.ACTION))));
        if (phase.equals("REWARD")) assertFalse(game.last(a, MessageType.RUN_STATE).fields().get(Message.WAITING).contains("p2"));
        var after = List.copyOf(a.sent); game.loop.handleDisconnect(c);
        assertEquals(after, a.sent, "중복 끊김은 변화 없음");
    }
}
