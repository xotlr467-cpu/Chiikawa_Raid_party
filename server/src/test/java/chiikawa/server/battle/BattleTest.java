package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RejectCode;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class BattleTest {

    private static final long SEED = 42L;

    private static PlayerEntry entry(String nickname, Character character) {
        return new PlayerEntry(nickname, character, true);
    }

    private static Battle twoPlayers() {
        return new Battle(List.of(entry("태식", Character.USAGI), entry("지용", Character.CHIIKAWA)),
                new Random(SEED));
    }

    private static String field(Message message, String key) {
        return message.field(key).orElseThrow();
    }

    private static BattleResult.Accepted accepted(BattleResult result) {
        return assertInstanceOf(BattleResult.Accepted.class, result);
    }

    private static Message state(BattleResult.Accepted result) {
        Message state = result.toAll().get(0);
        assertEquals(MessageType.BATTLE_STATE, state.type());
        return state;
    }

    private static int monsterHpAfterStart(PlayerEntry... players) {
        Message state = state(accepted(new Battle(List.of(players), new Random(SEED)).start()));
        return MonsterEntry.decode(field(state, "monster")).hp();
    }

    @Nested
    class Skeleton {

        @Test
        void acceptsOneToThreePlayers() {
            Battle one = new Battle(List.of(entry("가", Character.USAGI)), new Random(SEED));
            Battle three = new Battle(List.of(entry("가", Character.USAGI), entry("나", Character.USAGI),
                    entry("다", Character.USAGI)), new Random(SEED));

            assertEquals(1, BattlePlayerEntry.decodeList(field(one.snapshot(0), "players")).size());
            assertEquals(3, BattlePlayerEntry.decodeList(field(three.snapshot(0), "players")).size());
        }

        @Test
        void rejectsWrongPlayerCount() {
            assertThrows(IllegalArgumentException.class, () -> new Battle(List.of(), new Random(SEED)));
            assertThrows(IllegalArgumentException.class, () -> new Battle(List.of(
                    entry("가", Character.USAGI), entry("나", Character.USAGI),
                    entry("다", Character.USAGI), entry("라", Character.USAGI)), new Random(SEED)));
        }

        @Test
        void rejectsPlayerWithoutCharacter() {
            assertThrows(IllegalArgumentException.class,
                    () -> new Battle(List.of(entry("가", null)), new Random(SEED)));
        }

        @Test
        void hasNoCurrentTurnBeforeStart() {
            Battle battle = twoPlayers();

            assertTrue(battle.currentTurn().isEmpty());
            assertEquals(0L, battle.turnSeq());
        }

        @Test
        void snapshotCarriesMonsterAndPlayersInJoinOrder() {
            Message snapshot = twoPlayers().snapshot(60000);

            assertEquals(MessageType.BATTLE_STATE, snapshot.type());
            assertEquals("ONGOING", field(snapshot, "result"));
            assertEquals(new MonsterEntry("큰괴물", 80, 80, 0, 0, MonsterAction.CLAW),
                    MonsterEntry.decode(field(snapshot, "monster")));
            assertEquals(List.of("태식", "지용"), BattlePlayerEntry.decodeList(field(snapshot, "players"))
                    .stream().map(BattlePlayerEntry::nickname).toList());
        }

        @Test
        void snapshotShowsNoTurnAndNoTimeWhenNoPlayerIsActing() {
            Message snapshot = twoPlayers().snapshot(60000);

            assertEquals("", field(snapshot, "turn"));
            assertEquals("0", field(snapshot, "timeLeftMs"));
        }
    }

    @Nested
    class TurnOrder {

        @Test
        void startBeginsRoundOneWithFirstPlayerAndClawIntent() {
            Battle battle = twoPlayers();

            Message state = state(accepted(battle.start()));

            assertEquals("1", field(state, "round"));
            assertEquals("태식", field(state, "turn"));
            assertEquals("ONGOING", field(state, "result"));
            assertEquals(MonsterAction.CLAW, MonsterEntry.decode(field(state, "monster")).intent());
            assertEquals(Optional.of("태식"), battle.currentTurn());
        }

        @Test
        void startGivesMonsterHpByPlayerCount() {
            assertEquals(45, monsterHpAfterStart(entry("가", Character.USAGI)));
            assertEquals(80, monsterHpAfterStart(entry("가", Character.USAGI), entry("나", Character.USAGI)));
            assertEquals(110, monsterHpAfterStart(entry("가", Character.USAGI), entry("나", Character.USAGI),
                    entry("다", Character.USAGI)));
        }

        @Test
        void startOnlySendsHandToFirstPlayer() {
            BattleResult.Accepted result = accepted(twoPlayers().start());

            assertTrue(result.logs().isEmpty());
            assertEquals(Set.of("태식"), result.hands().keySet());
        }

        @Test
        void startTwiceIsAProgrammingError() {
            Battle battle = twoPlayers();
            battle.start();

            assertThrows(IllegalStateException.class, battle::start);
        }

        @Test
        void endTurnMovesToNextPlayerAndRaisesTurnSeqByOne() {
            Battle battle = twoPlayers();
            battle.start();
            long seq = battle.turnSeq();

            Message state = state(accepted(battle.endTurn("태식")));

            assertEquals("1", field(state, "round"));
            assertEquals("지용", field(state, "turn"));
            assertEquals(Optional.of("지용"), battle.currentTurn());
            assertEquals(seq + 1, battle.turnSeq());
        }

        @Test
        void lastPlayerEndTurnGoesThroughMonsterToNextRound() {
            Battle battle = twoPlayers();
            battle.start();
            battle.endTurn("태식");

            BattleResult.Accepted result = accepted(battle.endTurn("지용"));

            assertEquals(1, result.logs().size());
            assertEquals(MessageType.BATTLE_LOG, result.logs().get(0).type());
            assertEquals("@MONSTER", field(result.logs().get(0), "actor"));
            assertEquals("2", field(state(result), "round"));
            assertEquals("태식", field(state(result), "turn"));
        }

        @Test
        void soloPlayerGetsTurnAgainInNextRound() {
            Battle battle = new Battle(List.of(entry("가", Character.USAGI)), new Random(SEED));
            battle.start();

            Message state = state(accepted(battle.endTurn("가")));

            assertEquals("2", field(state, "round"));
            assertEquals("가", field(state, "turn"));
        }

        @Test
        void downAndLeftPlayersAreSkipped() {
            Battle battle = new Battle(List.of(entry("가", Character.USAGI), entry("나", Character.USAGI),
                    entry("다", Character.USAGI)), new Random(SEED));
            battle.start();
            battle.player("나").markDown();

            assertEquals("다", field(state(accepted(battle.endTurn("가"))), "turn"));

            battle.player("가").markLeft();
            Message nextRound = state(accepted(battle.endTurn("다")));

            assertEquals("2", field(nextRound, "round"));
            assertEquals("다", field(nextRound, "turn"));
        }

        @Test
        void handsGoToPreviousPlayerThenNewPlayer() {
            Battle battle = twoPlayers();
            battle.start();

            BattleResult.Accepted result = accepted(battle.endTurn("태식"));

            assertEquals(List.of("태식", "지용"), List.copyOf(result.hands().keySet()));
            result.hands().values().forEach(hand -> assertEquals(MessageType.HAND, hand.type()));
        }

        @Test
        void endTurnFromOtherPlayerIsRejectedAndChangesNothing() {
            Battle battle = twoPlayers();
            battle.start();
            long seq = battle.turnSeq();
            String before = battle.snapshot(1000).toString();

            assertEquals(new BattleResult.Rejected(RejectCode.NOT_YOUR_TURN), battle.endTurn("지용"));

            assertEquals(seq, battle.turnSeq());
            assertEquals(before, battle.snapshot(1000).toString());
        }

        @Test
        void sameEndTurnTwiceIsRejectedTheSecondTime() {
            Battle battle = twoPlayers();
            battle.start();
            battle.endTurn("태식");

            assertEquals(new BattleResult.Rejected(RejectCode.NOT_YOUR_TURN), battle.endTurn("태식"));
        }

        @Test
        void unknownNicknameIsRejected() {
            Battle battle = twoPlayers();
            battle.start();

            assertEquals(new BattleResult.Rejected(RejectCode.NOT_YOUR_TURN), battle.endTurn("없는사람"));
        }
    }

    @Nested
    class TurnTimeout {

        @Test
        void currentTurnTimeoutActsLikeEndTurnWithTimeoutLogFirst() {
            Battle battle = twoPlayers();
            battle.start();
            long seq = battle.turnSeq();

            BattleResult.Accepted result = accepted(battle.timeout(seq));

            assertEquals(1, result.logs().size());
            Message log = result.logs().get(0);
            assertEquals("태식", field(log, "actor"));
            assertEquals("TIMEOUT", field(log, "action"));
            assertEquals("", field(log, "effects"));
            assertEquals("지용", field(state(result), "turn"));
            assertEquals(seq + 1, battle.turnSeq());
        }

        @Test
        void timeoutOfLastPlayerLogsTimeoutBeforeMonsterAction() {
            Battle battle = twoPlayers();
            battle.start();
            battle.endTurn("태식");

            BattleResult.Accepted result = accepted(battle.timeout(battle.turnSeq()));

            assertEquals(List.of("지용", "@MONSTER"),
                    result.logs().stream().map(log -> field(log, "actor")).toList());
            assertEquals("2", field(state(result), "round"));
        }

        @Test
        void oldTurnTimeoutChangesNothing() {
            Battle battle = twoPlayers();
            battle.start();
            long oldSeq = battle.turnSeq();
            battle.endTurn("태식");
            long seq = battle.turnSeq();

            assertEquals(BattleResult.Accepted.unchanged(), battle.timeout(oldSeq));

            assertEquals(seq, battle.turnSeq());
            assertEquals(Optional.of("지용"), battle.currentTurn());
        }

        @Test
        void timeoutBeforeStartChangesNothing() {
            Battle battle = twoPlayers();

            assertEquals(BattleResult.Accepted.unchanged(), battle.timeout(battle.turnSeq()));

            assertTrue(battle.currentTurn().isEmpty());
        }
    }
}
