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
            assertEquals(new MonsterEntry("데카츠요", 85, 85, 0, 0, MonsterAction.PUNCH),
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
            assertEquals(MonsterAction.PUNCH, MonsterEntry.decode(field(state, "monster")).intent());
            assertEquals(Optional.of("태식"), battle.currentTurn());
        }

        @Test
        void startGivesMonsterHpByPlayerCount() {
            assertEquals(40, monsterHpAfterStart(entry("가", Character.USAGI)));
            assertEquals(85, monsterHpAfterStart(entry("가", Character.USAGI), entry("나", Character.USAGI)));
            assertEquals(200, monsterHpAfterStart(entry("가", Character.USAGI), entry("나", Character.USAGI),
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
            assertEquals(34, MonsterEntry.decode(field(state(result), "monster")).hp());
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
            int hpBefore = battle.player("가").hp();

            accepted(battle.play("가", ura.id(), null));

            assertEquals(1, battle.player("가").energy());
            assertEquals(hpBefore - 2, battle.player("가").hp());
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

    @Nested
    class MonsterTurn {

        private Battle solo() {
            Battle battle = new Battle(List.of(entry("가", Character.CHIIKAWA)), new Random(SEED));
            battle.start();
            return battle;
        }

        private Battle pair() {
            Battle battle = twoPlayers();
            battle.start();
            return battle;
        }

        private Battle trio() {
            Battle battle = new Battle(List.of(entry("가", Character.CHIIKAWA), entry("나", Character.HACHIWARE),
                    entry("다", Character.USAGI)), new Random(SEED));
            battle.start();
            return battle;
        }

        /** 지용까지 턴을 넘겨 몬스터 행동이 담긴 결과를 얻는다. */
        private BattleResult.Accepted endRound(Battle battle) {
            battle.endTurn("태식");
            return accepted(battle.endTurn("지용"));
        }

        private Message monsterLog(BattleResult.Accepted result) {
            return result.logs().stream()
                    .filter(log -> field(log, "actor").equals("@MONSTER"))
                    .findFirst()
                    .orElseThrow();
        }

        private List<EffectEntry> effects(Message log) {
            return EffectEntry.decodeList(field(log, "effects"));
        }

        private MonsterEntry monster(BattleResult.Accepted result) {
            return MonsterEntry.decode(field(state(result), "monster"));
        }

        private List<String> actions(BattleResult.Accepted result) {
            return result.logs().stream().map(log -> field(log, "action")).toList();
        }

        @Test
        void actsInFixedOrderAndAnnouncesNextAction() {
            Battle battle = solo();
            List<String> done = new java.util.ArrayList<>();
            List<MonsterAction> announced = new java.util.ArrayList<>();
            for (int i = 0; i < 4; i++) {
                BattleResult.Accepted result = accepted(battle.endTurn("가"));
                done.add(field(monsterLog(result), "action"));
                announced.add(monster(result).intent());
            }

            assertEquals(List.of("PUNCH", "SWING", "CHARGE", "PUNCH"), done);
            assertEquals(List.of(MonsterAction.SWING, MonsterAction.CHARGE, MonsterAction.PUNCH, MonsterAction.SWING),
                    announced);
        }

        @Test
        void clawHitsOneLivingPlayerForEight() {
            Battle battle = pair();

            List<EffectEntry> effects = effects(monsterLog(endRound(battle)));

            assertEquals(1, effects.size());
            assertEquals("DAMAGE", effects.get(0).kind());
            assertEquals(8, effects.get(0).amount());
            assertEquals(8, battle.player("태식").maxHp() - battle.player("태식").hp()
                    + battle.player("지용").maxHp() - battle.player("지용").hp());
        }

        @Test
        void clawGoesThroughShieldFirst() {
            Battle battle = pair();
            battle.endTurn("태식");
            battle.player("태식").setShield(6);
            battle.player("지용").setShield(6);

            List<EffectEntry> effects = effects(monsterLog(accepted(battle.endTurn("지용"))));

            assertEquals(List.of("BLOCKED", "DAMAGE"), effects.stream().map(EffectEntry::kind).toList());
            assertEquals(List.of(6, 2), effects.stream().map(EffectEntry::amount).toList());
        }

        @Test
        void sweepHitsEveryLivingPlayerForFive() {
            Battle battle = pair();
            endRound(battle);
            int firstHp = battle.player("태식").hp();
            int secondHp = battle.player("지용").hp();

            BattleResult.Accepted result = endRound(battle);

            assertEquals("SWING", field(monsterLog(result), "action"));
            assertEquals(firstHp - 5, battle.player("태식").hp());
            assertEquals(secondHp - 5, battle.player("지용").hp());
        }

        @Test
        void hunkerGivesMonsterShieldAndBuff() {
            Battle battle = solo();
            battle.endTurn("가");
            battle.endTurn("가");

            BattleResult.Accepted result = accepted(battle.endTurn("가"));

            assertEquals(List.of(new EffectEntry("@MONSTER", "SHIELD", 10), new EffectEntry("@MONSTER", "BUFF", 3)),
                    effects(monsterLog(result)));
            assertEquals(10, monster(result).shield());
            assertEquals(3, monster(result).buff());
        }

        @Test
        void monsterBuffIsSpentOnNextAttackAndShieldDisappears() {
            Battle battle = solo();
            battle.endTurn("가");
            battle.endTurn("가");
            battle.endTurn("가");
            int hpBefore = battle.player("가").hp();

            BattleResult.Accepted result = accepted(battle.endTurn("가"));

            assertEquals(hpBefore - 11, battle.player("가").hp(), "주먹질 8 + 강화 3");
            assertEquals(0, monster(result).shield());
            assertEquals(0, monster(result).buff());
        }

        @Test
        void playerShieldStaysUntilOwnTurnEvenAfterMonsterTurn() {
            Battle battle = pair();
            battle.endTurn("태식");
            battle.player("태식").setShield(100);

            battle.endTurn("지용");

            assertEquals(Optional.of("태식"), battle.currentTurn());
            assertEquals(0, battle.player("태식").shield(), "내 차례 시작 때 사라진다");
        }

        // ---- 쓰러짐 ----

        @Test
        void playerAtZeroHpFallsAndIsLogged() {
            Battle battle = pair();
            endRound(battle);
            battle.endTurn("태식");
            battle.player("지용").setHp(1);

            BattleResult.Accepted result = accepted(battle.endTurn("지용"));

            assertEquals(List.of("SWING", "DOWN"), actions(result));
            assertEquals("지용", field(result.logs().get(1), "actor"));
            assertEquals("", field(result.logs().get(1), "effects"));
            assertEquals(BattlePlayer.State.DOWN, battle.player("지용").state());
            assertEquals("ONGOING", field(state(result), "result"));
        }

        @Test
        void fallenPlayerIsSkippedAndNeverTargetedAgain() {
            Battle battle = pair();
            battle.player("지용").setHp(0);
            battle.player("지용").markDown();
            int fallenHp = battle.player("지용").hp();

            for (int i = 0; i < 3; i++) {
                assertEquals("태식", field(state(accepted(battle.endTurn("태식"))), "turn"));
            }

            assertEquals(fallenHp, battle.player("지용").hp());
            assertEquals(new BattleResult.Rejected(RejectCode.NOT_YOUR_TURN), battle.endTurn("지용"));
        }

        @Test
        void fallenPlayerIsAnInvalidAllyTarget() {
            Battle battle = new Battle(List.of(entry("가", Character.CHIIKAWA), entry("나", Character.USAGI)),
                    new Random(SEED));
            battle.start();
            Card guard = battle.player("가").pile().hand().stream()
                    .filter(card -> card.kind() == CardKind.GUARD).findFirst().orElseThrow();
            battle.player("나").markDown();

            assertEquals(new BattleResult.Rejected(RejectCode.TARGET_INVALID), battle.play("가", guard.id(), "나"));
        }

        // ---- 승리 ----

        private Card firstOfKind(Battle battle, String nickname, CardKind kind) {
            for (int i = 0; i < 3; i++) {
                Optional<Card> found = battle.player(nickname).pile().hand().stream()
                        .filter(card -> card.kind() == kind).findFirst();
                if (found.isPresent()) {
                    return found.get();
                }
                battle.player(nickname).setHp(battle.player(nickname).maxHp());
                battle.endTurn(nickname);
            }
            throw new AssertionError("손패에 없음: " + kind);
        }

        private Battle soloUsagi() {
            Battle battle = new Battle(List.of(entry("가", Character.USAGI)), new Random(SEED));
            battle.start();
            return battle;
        }

        @Test
        void monsterAtZeroEndsBattleWithVictoryRightAway() {
            Battle battle = soloUsagi();
            Card combo = firstOfKind(battle, "가", CardKind.COMBO);
            battle.player("가").setBuff(0);
            long seq = battle.turnSeq();
            monsterOf(battle).setHp(1);

            BattleResult.Accepted result = accepted(battle.play("가", combo.id(), null));

            assertEquals(List.of(new EffectEntry("@MONSTER", "DAMAGE", 1)),
                    EffectEntry.decodeList(field(result.logs().get(0), "effects")), "남은 타격은 버린다");
            assertEquals("VICTORY", field(state(result), "result"));
            assertEquals("", field(state(result), "turn"));
            assertEquals("0", field(state(result), "timeLeftMs"));
            assertEquals(MessageType.BATTLE_END, result.toAll().get(1).type());
            assertEquals("VICTORY", field(result.toAll().get(1), "result"));
            assertTrue(battle.currentTurn().isEmpty());
            assertEquals(seq + 1, battle.turnSeq(), "끝나면 지난 시간 초과가 맞지 않게 번호가 바뀐다");
        }

        private Monster monsterOf(Battle battle) {
            return battle.monster();
        }

        @Test
        void victoryComesBeforeDefeatChecks() {
            Battle battle = soloUsagi();
            Card combo = firstOfKind(battle, "가", CardKind.COMBO);
            monsterOf(battle).setHp(1);

            accepted(battle.play("가", combo.id(), null));

            assertEquals(new BattleResult.Rejected(RejectCode.BATTLE_OVER), battle.endTurn("가"));
        }

        // ---- 패배와 자기 HP 0 ----

        @Test
        void uraSelfKnockoutMovesToNextPlayer() {
            Battle battle = new Battle(List.of(entry("가", Character.USAGI), entry("나", Character.CHIIKAWA)),
                    new Random(SEED));
            battle.start();
            for (int i = 0; battle.player("가").pile().findInHand(uraId(battle)).isEmpty() && i < 3; i++) {
                battle.endTurn("가");
                battle.endTurn("나");
                battle.player("가").setHp(30);
            }
            battle.player("가").setHp(2);

            BattleResult.Accepted result = accepted(battle.play("가", uraId(battle), null));

            assertEquals(List.of("URA", "DOWN"), actions(result));
            assertEquals(Optional.of("나"), battle.currentTurn());
            assertEquals("", field(result.hands().get("가"), "cards"));
            assertEquals(5, HandCard.decodeList(field(result.hands().get("나"), "cards")).size());
        }

        private String uraId(Battle battle) {
            return battle.player("가").pile().hand().stream()
                    .filter(card -> card.kind() == CardKind.URA)
                    .map(Card::id)
                    .findFirst()
                    .orElse("없음");
        }

        @Test
        void uraSelfKnockoutOfLastPlayerIsDefeat() {
            Battle battle = soloUsagi();
            Card ura = firstOfKind(battle, "가", CardKind.URA);
            battle.player("가").setHp(1);

            BattleResult.Accepted result = accepted(battle.play("가", ura.id(), null));

            assertEquals(List.of("URA", "DOWN"), actions(result));
            assertEquals("DEFEAT", field(state(result), "result"));
            assertEquals("DEFEAT", field(result.toAll().get(1), "result"));
            assertEquals(BattlePlayer.State.DOWN, battle.player("가").state());
        }

        @Test
        void sweepKnockingOutEveryoneIsDefeat() {
            Battle battle = pair();
            endRound(battle);
            battle.endTurn("태식");
            battle.player("태식").setHp(1);
            battle.player("지용").setHp(1);

            BattleResult.Accepted result = accepted(battle.endTurn("지용"));

            assertEquals(List.of("SWING", "DOWN", "DOWN"), actions(result));
            assertEquals("DEFEAT", field(state(result), "result"));
            assertEquals("", field(state(result), "turn"));
            assertEquals("2", field(state(result), "round"), "다음 라운드로 넘어가지 않는다");
            assertEquals(MessageType.BATTLE_END, result.toAll().get(1).type());
        }

        @Test
        void requestsAfterEndAreRejectedAndChangeNothing() {
            Battle battle = solo();
            battle.player("가").setHp(1);
            accepted(battle.endTurn("가"));
            long seq = battle.turnSeq();
            String before = battle.snapshot(1000).toString();

            for (int i = 0; i < 20; i++) {
                assertEquals(new BattleResult.Rejected(RejectCode.BATTLE_OVER), battle.endTurn("가"));
                assertEquals(new BattleResult.Rejected(RejectCode.BATTLE_OVER), battle.play("가", "c1", null));
            }
            assertEquals(BattleResult.Accepted.unchanged(), battle.timeout(seq));
            assertEquals(BattleResult.Accepted.unchanged(), battle.leave("가"));

            assertEquals(before, battle.snapshot(1000).toString());
        }

        // ---- 연결 끊김 ----

        @Test
        void leaveDuringOtherTurnKeepsTurn() {
            Battle battle = pair();
            long seq = battle.turnSeq();

            BattleResult.Accepted result = accepted(battle.leave("지용"));

            assertEquals(List.of("LEFT"), actions(result));
            assertEquals("지용", field(result.logs().get(0), "actor"));
            assertEquals(BattlePlayer.State.LEFT, battle.player("지용").state());
            assertEquals(Optional.of("태식"), battle.currentTurn());
            assertEquals(seq, battle.turnSeq());
            assertTrue(result.hands().isEmpty());
        }

        @Test
        void leaveOnOwnTurnMovesToNextPlayer() {
            Battle battle = trio();
            battle.endTurn("가");
            long seq = battle.turnSeq();

            BattleResult.Accepted result = accepted(battle.leave("나"));

            assertEquals(List.of("LEFT"), actions(result));
            assertEquals(Optional.of("다"), battle.currentTurn());
            assertEquals(seq + 1, battle.turnSeq());
            assertEquals(5, HandCard.decodeList(field(result.hands().get("다"), "cards")).size());
        }

        @Test
        void leaveOfLastPlayerInRoundGoesToMonster() {
            Battle battle = pair();
            battle.endTurn("태식");

            BattleResult.Accepted result = accepted(battle.leave("지용"));

            assertEquals(List.of("LEFT", "PUNCH"), actions(result));
            assertEquals("2", field(state(result), "round"));
            assertEquals(Optional.of("태식"), battle.currentTurn());
        }

        @Test
        void leftPlayerIsSkippedAndNotAttacked() {
            Battle battle = pair();
            battle.leave("지용");
            int hp = battle.player("지용").hp();

            for (int i = 0; i < 3; i++) {
                battle.endTurn("태식");
            }

            assertEquals(hp, battle.player("지용").hp());
        }

        @Test
        void lastLivingPlayerLeavingIsDefeat() {
            Battle battle = pair();
            battle.leave("지용");

            BattleResult.Accepted result = accepted(battle.leave("태식"));

            assertEquals(List.of("LEFT"), actions(result));
            assertEquals("DEFEAT", field(state(result), "result"));
            assertEquals(MessageType.BATTLE_END, result.toAll().get(1).type());
        }

        @Test
        void fallenPlayerLeavingOnlyChangesState() {
            Battle battle = trio();
            battle.player("다").setHp(0);
            battle.player("다").markDown();

            BattleResult.Accepted result = accepted(battle.leave("다"));

            assertEquals(List.of("LEFT"), actions(result));
            assertEquals(BattlePlayer.State.LEFT, battle.player("다").state());
            assertEquals(Optional.of("가"), battle.currentTurn());
        }

        @Test
        void leavingTwiceOrUnknownChangesNothing() {
            Battle battle = pair();
            battle.leave("지용");

            assertEquals(BattleResult.Accepted.unchanged(), battle.leave("지용"));
            assertEquals(BattleResult.Accepted.unchanged(), battle.leave("없는사람"));
        }
    }

    @Nested
    class WholeBattle {

        private static final int MAX_ROUNDS = 200;

        private static final List<Character> CHARACTERS =
                List.of(Character.USAGI, Character.HACHIWARE, Character.CHIIKAWA);

        private String playOut(int playerCount, long seed) {
            List<PlayerEntry> entries = new java.util.ArrayList<>();
            for (int i = 0; i < playerCount; i++) {
                entries.add(entry("P" + (i + 1), CHARACTERS.get(i)));
            }
            Battle battle = new Battle(entries, new Random(seed));
            BattleResult result = battle.start();
            while (battle.currentTurn().isPresent()) {
                String nickname = battle.currentTurn().orElseThrow();
                assertTrue(Integer.parseInt(field(battle.snapshot(0), "round")) <= MAX_ROUNDS, "라운드가 너무 길다");
                result = playAttackCards(battle, nickname, result);
                if (battle.currentTurn().filter(nickname::equals).isPresent()) {
                    result = battle.endTurn(nickname);
                }
            }
            BattleResult.Accepted last = accepted(result);
            assertEquals(MessageType.BATTLE_END, last.toAll().get(last.toAll().size() - 1).type());
            return field(battle.snapshot(0), "result");
        }

        private BattleResult playAttackCards(Battle battle, String nickname, BattleResult last) {
            BattlePlayer player = battle.player(nickname);
            BattleResult result = last;
            for (Card card : player.pile().hand()) {
                boolean attack = card.kind().effects().stream()
                        .anyMatch(effect -> effect.kind() == chiikawa.common.model.EffectKind.DAMAGE);
                if (attack && player.energy() >= card.kind().cost()
                        && battle.currentTurn().filter(nickname::equals).isPresent()) {
                    result = accepted(battle.play(nickname, card.id(), null));
                }
            }
            return result;
        }

        @Test
        void everyBattleEndsWithinTwoHundredRounds() {
            for (int playerCount = 1; playerCount <= 3; playerCount++) {
                for (long seed = 1; seed <= 5; seed++) {
                    String outcome = playOut(playerCount, seed);
                    assertTrue(outcome.equals("VICTORY") || outcome.equals("DEFEAT"), outcome);
                }
            }
        }

        @Test
        void sameSeedEndsTheSameWay() {
            assertEquals(playOut(3, 1), playOut(3, 1));
        }
    }
}
