package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.MonsterEntry;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.MessageType;
import chiikawa.common.protocol.PlayerEntry;
import java.util.List;
import java.util.Random;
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
}
