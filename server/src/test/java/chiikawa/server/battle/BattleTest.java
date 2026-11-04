package chiikawa.server.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.common.model.CardKind;
import chiikawa.common.model.Character;
import chiikawa.common.model.MonsterAction;
import chiikawa.common.protocol.BattleEntries.BattlePlayerEntry;
import chiikawa.common.protocol.BattleEntries.EffectEntry;
import chiikawa.common.protocol.BattleEntries.HandCard;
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

    @Nested
    class Cards {

        /** 지금 차례인 사람의 손패에 그 종류가 나올 때까지 턴을 넘긴다. 덱이 10장이라 2턴 안에 나온다. */
        private Card soloDrawUntil(Battle battle, String nickname, CardKind kind) {
            for (int i = 0; i < 3; i++) {
                Optional<Card> found = battle.player(nickname).pile().hand().stream()
                        .filter(card -> card.kind() == kind)
                        .findFirst();
                if (found.isPresent()) {
                    return found.get();
                }
                battle.endTurn(nickname);
            }
            throw new AssertionError("손패에 없음: " + kind);
        }

        private Battle solo(Character character) {
            Battle battle = new Battle(List.of(entry("가", character)), new Random(SEED));
            battle.start();
            return battle;
        }

        private Battle chiikawaWithAlly() {
            Battle battle = new Battle(List.of(entry("가", Character.CHIIKAWA), entry("나", Character.USAGI)),
                    new Random(SEED));
            battle.start();
            return battle;
        }

        private void assertRejectedWithoutChange(Battle battle, RejectCode code, String nickname, String cardId,
                String target) {
            String before = battle.snapshot(1000).toString();
            List<Card> hand = battle.player(battle.currentTurn().orElseThrow()).pile().hand();

            assertEquals(new BattleResult.Rejected(code), battle.play(nickname, cardId, target));

            assertEquals(before, battle.snapshot(1000).toString());
            assertEquals(hand, battle.player(battle.currentTurn().orElseThrow()).pile().hand());
        }

        // ---- 턴 시작과 끝 ----

        @Test
        void firstStateMatchesContractExample() {
            Battle battle = twoPlayers();

            List<BattlePlayerEntry> players = BattlePlayerEntry.decodeList(
                    field(state(accepted(battle.start())), "players"));

            assertEquals(new BattlePlayerEntry("태식", Character.USAGI, 30, 30, 0, 0, 3, 5, 5, 0, "ALIVE"), players.get(0));
            assertEquals(new BattlePlayerEntry("지용", Character.CHIIKAWA, 40, 40, 0, 0, 0, 0, 10, 0, "ALIVE"), players.get(1));
        }

        @Test
        void cardsAreNumberedInJoinOrderWithoutOverlap() {
            Battle battle = twoPlayers();
            battle.start();

            List<HandCard> first = HandCard.decodeList(field(accepted(battle.endTurn("태식")).hands().get("지용"), "cards"));

            assertEquals(5, first.size());
            first.forEach(card -> assertTrue(Integer.parseInt(card.id().substring(1)) > 10, card.id()));
        }

        @Test
        void startSendsFiveCardsOnlyToFirstPlayer() {
            BattleResult.Accepted result = accepted(twoPlayers().start());

            assertEquals(5, HandCard.decodeList(field(result.hands().get("태식"), "cards")).size());
            assertEquals(Set.of("태식"), result.hands().keySet());
        }

        @Test
        void endTurnEmptiesOldHandAndFillsNewHand() {
            Battle battle = twoPlayers();
            battle.start();

            BattleResult.Accepted result = accepted(battle.endTurn("태식"));

            assertEquals("", field(result.hands().get("태식"), "cards"));
            assertEquals(5, HandCard.decodeList(field(result.hands().get("지용"), "cards")).size());
            BattlePlayerEntry first = BattlePlayerEntry.decodeList(field(state(result), "players")).get(0);
            assertEquals(0, first.energy());
            assertEquals(5, first.discardSize());
        }

        @Test
        void soloPlayerGetsNewHandAfterEndTurn() {
            Battle battle = solo(Character.USAGI);

            BattleResult.Accepted result = accepted(battle.endTurn("가"));

            assertEquals(5, HandCard.decodeList(field(result.hands().get("가"), "cards")).size());
        }

        @Test
        void shieldLastsUntilOwnNextTurnStarts() {
            Battle battle = solo(Character.USAGI);
            battle.player("가").setShield(5);

            battle.endTurn("가");

            assertEquals(0, battle.player("가").shield());
        }

        @Test
        void timeoutAlsoEndsTurnProperly() {
            Battle battle = twoPlayers();
            battle.start();

            BattleResult.Accepted result = accepted(battle.timeout(battle.turnSeq()));

            assertEquals("", field(result.hands().get("태식"), "cards"));
            assertEquals(5, HandCard.decodeList(field(result.hands().get("지용"), "cards")).size());
        }

        @Test
        void selfBuffSurvivesThisTurnEndAndGoesAtNextTurnEnd() {
            Battle battle = solo(Character.HACHIWARE);
            Card boost = soloDrawUntil(battle, "가", CardKind.BOOST);
            accepted(battle.play("가", boost.id(), "가"));

            battle.endTurn("가");
            assertEquals(3, battle.player("가").buff());

            battle.endTurn("가");
            assertEquals(0, battle.player("가").buff());
        }

        // ---- 거절 (검사 순서 3~6) ----

        @Test
        void notYourTurnComesFirst() {
            Battle battle = twoPlayers();
            battle.start();

            assertRejectedWithoutChange(battle, RejectCode.NOT_YOUR_TURN, "지용", "없는번호", null);
        }

        @Test
        void unknownCardIsRejected() {
            assertRejectedWithoutChange(solo(Character.USAGI), RejectCode.CARD_NOT_IN_HAND, "가", "c999", null);
        }

        @Test
        void cardInDeckIsNotInHand() {
            Battle battle = solo(Character.USAGI);
            Card inDeck = battle.player("가").pile().hand().get(0);
            battle.endTurn("가");
            battle.player("가").pile().discardHand();

            assertRejectedWithoutChange(battle, RejectCode.CARD_NOT_IN_HAND, "가", inDeck.id(), null);
        }

        @Test
        void usedCardCannotBeUsedAgain() {
            Battle battle = solo(Character.USAGI);
            Card combo = soloDrawUntil(battle, "가", CardKind.COMBO);
            accepted(battle.play("가", combo.id(), null));

            assertRejectedWithoutChange(battle, RejectCode.CARD_NOT_IN_HAND, "가", combo.id(), null);
        }

        @Test
        void notEnoughEnergyIsRejected() {
            Battle battle = solo(Character.USAGI);
            Card combo = soloDrawUntil(battle, "가", CardKind.COMBO);
            battle.player("가").setEnergy(0);

            assertRejectedWithoutChange(battle, RejectCode.NOT_ENOUGH_ENERGY, "가", combo.id(), null);
        }

        @Test
        void energyIsCheckedBeforeTarget() {
            Battle battle = solo(Character.USAGI);
            Card combo = soloDrawUntil(battle, "가", CardKind.COMBO);
            battle.player("가").setEnergy(0);

            assertRejectedWithoutChange(battle, RejectCode.NOT_ENOUGH_ENERGY, "가", combo.id(), "엉뚱한대상");
        }

        @Test
        void monsterCardAcceptsOnlyMonsterOrNothing() {
            Battle battle = solo(Character.USAGI);
            Card combo = soloDrawUntil(battle, "가", CardKind.COMBO);

            assertRejectedWithoutChange(battle, RejectCode.TARGET_INVALID, "가", combo.id(), "가");
            accepted(battle.play("가", combo.id(), "@MONSTER"));
        }

        @Test
        void selfCardRejectsAnyTarget() {
            Battle battle = solo(Character.USAGI);
            Card dodge = soloDrawUntil(battle, "가", CardKind.DODGE);

            assertRejectedWithoutChange(battle, RejectCode.TARGET_INVALID, "가", dodge.id(), "가");
        }

        @Test
        void allAlliesCardRejectsAnyTarget() {
            Battle battle = solo(Character.CHIIKAWA);
            Card guardAll = soloDrawUntil(battle, "가", CardKind.GUARD_ALL);

            assertRejectedWithoutChange(battle, RejectCode.TARGET_INVALID, "가", guardAll.id(), "가");
        }

        @Test
        void allyCardRequiresLivingAlly() {
            Battle battle = chiikawaWithAlly();
            Card guard = battle.player("가").pile().hand().stream()
                    .filter(card -> card.kind() == CardKind.GUARD).findFirst().orElseThrow();

            assertRejectedWithoutChange(battle, RejectCode.TARGET_INVALID, "가", guard.id(), null);
            assertRejectedWithoutChange(battle, RejectCode.TARGET_INVALID, "가", guard.id(), "없는사람");
            assertRejectedWithoutChange(battle, RejectCode.TARGET_INVALID, "가", guard.id(), "@MONSTER");
            battle.player("나").markDown();
            assertRejectedWithoutChange(battle, RejectCode.TARGET_INVALID, "가", guard.id(), "나");
            battle.player("나").markLeft();
            assertRejectedWithoutChange(battle, RejectCode.TARGET_INVALID, "가", guard.id(), "나");
        }

        // ---- 성공 ----

        @Test
        void playSpendsEnergyAppliesEffectsAndDiscardsCard() {
            Battle battle = solo(Character.USAGI);
            Card combo = soloDrawUntil(battle, "가", CardKind.COMBO);
            int handBefore = battle.player("가").pile().hand().size();
            int discardBefore = battle.player("가").pile().discardSize();

            BattleResult.Accepted result = accepted(battle.play("가", combo.id(), null));

            Message log = result.logs().get(0);
            assertEquals("가", field(log, "actor"));
            assertEquals("COMBO", field(log, "action"));
            assertEquals(List.of(new EffectEntry("@MONSTER", "DAMAGE", 3), new EffectEntry("@MONSTER", "DAMAGE", 3)),
                    EffectEntry.decodeList(field(log, "effects")));
            assertEquals(Set.of("가"), result.hands().keySet());
            assertEquals(handBefore - 1, HandCard.decodeList(field(result.hands().get("가"), "cards")).size());
            BattlePlayerEntry player = BattlePlayerEntry.decodeList(field(state(result), "players")).get(0);
            assertEquals(2, player.energy());
            assertEquals(handBefore - 1, player.handSize());
            assertEquals(discardBefore + 1, player.discardSize());
            assertEquals(39, MonsterEntry.decode(field(state(result), "monster")).hp());
        }

        @Test
        void playKeepsTurn() {
            Battle battle = solo(Character.USAGI);
            Card combo = soloDrawUntil(battle, "가", CardKind.COMBO);
            long seq = battle.turnSeq();

            accepted(battle.play("가", combo.id(), null));

            assertEquals(seq, battle.turnSeq());
            assertEquals(Optional.of("가"), battle.currentTurn());
        }

        @Test
        void freeCardWorksWithNoEnergyAndGivesEnergyBack() {
            Battle battle = solo(Character.USAGI);
            Card ura = soloDrawUntil(battle, "가", CardKind.URA);
            battle.player("가").setEnergy(0);

            accepted(battle.play("가", ura.id(), null));

            assertEquals(1, battle.player("가").energy());
            assertEquals(28, battle.player("가").hp());
        }

        @Test
        void allyCardReachesChosenAlly() {
            Battle battle = chiikawaWithAlly();
            Card guard = battle.player("가").pile().hand().stream()
                    .filter(card -> card.kind() == CardKind.GUARD).findFirst().orElseThrow();

            accepted(battle.play("가", guard.id(), "나"));

            assertEquals(6, battle.player("나").shield());
        }

        @Test
        void allAlliesCardSkipsFallenPlayers() {
            Battle battle = new Battle(List.of(entry("가", Character.CHIIKAWA), entry("나", Character.USAGI),
                    entry("다", Character.USAGI)), new Random(SEED));
            battle.start();
            battle.player("나").markDown();
            Card guardAll = soloDrawUntilAcrossRounds(battle);

            accepted(battle.play("가", guardAll.id(), null));

            assertEquals(5, battle.player("가").shield());
            assertEquals(0, battle.player("나").shield());
            assertEquals(5, battle.player("다").shield());
        }

        private Card soloDrawUntilAcrossRounds(Battle battle) {
            for (int i = 0; i < 3; i++) {
                Optional<Card> found = battle.player("가").pile().hand().stream()
                        .filter(card -> card.kind() == CardKind.GUARD_ALL).findFirst();
                if (found.isPresent()) {
                    return found.get();
                }
                battle.endTurn("가");
                battle.endTurn("다");
            }
            throw new AssertionError("손패에 없음");
        }

        @Test
        void sameSeedPlaysOutTheSameWay() {
            List<String> first = playedStates();
            List<String> second = playedStates();

            assertEquals(first, second);
        }

        private List<String> playedStates() {
            Battle battle = solo(Character.USAGI);
            List<String> states = new java.util.ArrayList<>();
            for (int i = 0; i < 4; i++) {
                states.add(battle.snapshot(0).toString());
                states.add(battle.player("가").pile().hand().toString());
                battle.endTurn("가");
            }
            return states;
        }
    }
}
