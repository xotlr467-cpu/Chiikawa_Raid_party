package chiikawa.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chiikawa.client.ConsoleBattleTest.Console;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** 004 콘솔: 지도 글자, 투표 명령, 전투 머리말, 판 기록. */
@Timeout(10)
class ConsoleRunTest {

    static final String MAP = "RUN_MAP nodes=1-1:BATTLE:GOBLIN,1-2:BATTLE:CHIMERA,2-1:REST:-,2-2:BATTLE:GOBLIN,"
            + "3-1:MID_BOSS:DEKATSUYO,4-1:BATTLE:GOBLIN,4-2:UPGRADE:-,5-1:FINAL_BOSS:ANOKO"
            + "|edges=1-1:2-1,1-2:2-1,1-2:2-2,2-1:3-1,2-2:3-1,3-1:4-1,3-1:4-2,4-1:5-1,4-2:5-1";
    static final String VOTE = "RUN_STATE phase=VOTE|floor=0|node=START|path=|options=1-1,1-2|votes=|waiting="
            + "|timeLeftMs=20000|totalRounds=0";

    static void startRun(Console console) throws Exception {
        console.sent.println("ROOM_STATE phase=IN_GAME|players=ts:USAGI:READY,jy:CHIIKAWA:READY|leader=ts");
        console.sent.println("GAME_START players=ts:USAGI:READY,jy:CHIIKAWA:READY");
        console.sent.println(MAP);
        console.await("지도를 받았습니다");
        console.sent.println(VOTE);
        console.await("갈 칸을 고르세요");
    }

    @Test
    void movingToBattleClearsOldHand() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.sent.println("HAND cards=c7:COMBO");
            console.sent.println("RUN_LOG event=MOVE|target=1-2|value=BATTLE");
            console.await("칸으로 갑니다");
            console.type("hand");
            console.await("손패가 비어 있습니다");
            console.type("leave");
            assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void oversizedPickKeepsConsoleAlive() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.type("pick 2147483648");
            console.type("leave");
            assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 지도를_위층부터_글자로_보인다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.type("map");
            assertEquals("5층 설산   5-1 최종보스(아노코)", console.await("5층"));
            assertEquals("3층 해변   3-1 중간보스(데카츠요)", console.await("3층"));
            assertEquals("2층 숲   2-1 휴식  2-2 일반 전투(고블린)", console.await("2층"));
            assertEquals("1층 숲  >1-1 일반 전투(고블린) >1-2 일반 전투(키메라)", console.await("1층"));
            assertEquals("시작 *", console.await("시작"));
            console.await("길: 1-1→2-1 1-2→2-1");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 처음_투표에서는_고를_칸이_표시된_지도를_보인다() throws Exception {
        try (Console console = new Console()) {
            console.sent.println("GAME_START players=ts:USAGI:READY,jy:CHIIKAWA:READY");
            console.sent.println(MAP);
            console.sent.println(VOTE);
            console.await("1층 숲  >1-1 일반 전투(고블린) >1-2 일반 전투(키메라)");
            console.await("갈 칸을 고르세요");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 투표_명령을_보내고_현황을_보인다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.await("1-1 일반 전투(고블린)");
            console.await("명령 안내: vote <칸> (예: vote 1-1)");
            console.type("vote 1-2");
            assertEquals("VOTE node=1-2", console.received.readLine());
            console.type("vote");
            console.await("사용법: vote <칸>");
            console.sent.println(VOTE.replace("votes=", "votes=ts:1-2,jy:1-2").replace("20000", "15000"));
            assertEquals("  1-2 일반 전투(키메라) ← ts, jy", console.await("1-2 일반 전투(키메라)"));
            console.type("status");
            console.await("갈 칸을 고르세요");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 이동_기록과_전투_머리말에_층과_칸_종류가_보인다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.sent.println("RUN_LOG event=MOVE|target=1-2|value=BATTLE");
            assertEquals("1-2 일반 전투 칸으로 갑니다", console.await("칸으로 갑니다"));
            // 규약 순서: RUN_LOG(MOVE) → BATTLE_STATE → RUN_STATE(BATTLE)
            console.sent.println("BATTLE_STATE round=1|turn=ts|timeLeftMs=60000|result=ONGOING"
                    + "|monster=키메라:38:38:0:0:POUNCE"
                    + "|players=ts:USAGI:30:30:0:0:3:5:5:0:ALIVE,jy:CHIIKAWA:40:40:0:0:0:0:10:0:ALIVE"
                    + "|monsterKind=CHIMERA");
            assertEquals("[1층 · 일반 전투] 키메라", console.await("[1층"));
            console.await("키메라 HP 38/38 보호막 0 | 다음 행동: 덮치기 (한 명에게 피해 7)");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 전투가_끝나도_판이_이어지면_명령을_받는다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.sent.println("BATTLE_END result=VICTORY");
            console.await("전투 승리!");
            console.sent.println(VOTE.replace("floor=0|node=START|path=", "floor=1|node=1-1|path=1-1")
                    .replace("options=1-1,1-2", "options=2-1"));
            console.await("2-1 휴식");
            console.type("vote 2-1");
            assertEquals("VOTE node=2-1", console.received.readLine());
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    static final String REWARD = "RUN_STATE phase=REWARD|floor=1|node=1-1|path=1-1|options=|votes=|waiting=ts,jy"
            + "|timeLeftMs=30000|totalRounds=3";

    @Test
    void 보상_후보를_보이고_번호나_skip으로_고른다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.sent.println(REWARD);
            assertEquals("보상을 고르는 중 (남은 시간 30초) · 아직: ts, jy", console.await("고르는 중"));
            console.sent.println("CHOICES kind=REWARD|options=r1:KONG,r2:TEARY_PUNCH+,r3:CHEER");
            console.await("보상 카드를 한 장 고르세요");
            assertEquals("  1. 콩 (기력 1) - 피해 5", console.await("1. 콩"));
            assertEquals("  2. 울먹 펀치 +1 (기력 1) - 피해 7, 자신 보호막 6, 자신 회복 2 [희귀]", console.await("2. 울먹 펀치 +1"));
            console.await("명령 안내: pick <1~3> (목록 순서) / pick skip / leave / deck");
            console.type("pick 4");
            console.await("1~3 중에서 고르거나 skip을 입력하세요");
            console.type("pick");
            console.await("사용법: pick <번호|skip>");
            console.type("pick 2");
            assertEquals("CHOOSE option=r2", console.received.readLine());
            console.type("pick skip");
            assertEquals("CHOOSE option=SKIP", console.received.readLine());
            console.type("pick r3");
            assertEquals("CHOOSE option=r3", console.received.readLine());
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 보상_기록과_남은_사람이_보인다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.sent.println(REWARD);
            console.sent.println("RUN_LOG event=REVIVE|target=ts|value=6");
            assertEquals("ts HP 6으로 다시 일어남", console.await("다시 일어남"));
            console.sent.println("RUN_LOG event=GAIN|target=jy|value=CHEER_SONG");
            assertEquals("jy 카드 얻음: 응원가", console.await("카드 얻음"));
            console.sent.println(REWARD.replace("waiting=ts,jy", "waiting=ts"));
            console.await("다른 사람을 기다리는 중: ts");
            console.type("pick 1");
            console.await("지금은 고를 것이 없습니다");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 휴식_결과와_강화_후보를_보이고_카드_번호로_고른다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.sent.println("RUN_LOG event=MOVE|target=2-1|value=REST");
            console.sent.println("RUN_LOG event=HEAL|target=jy|value=9");
            assertEquals("jy HP 9 회복", console.await("회복"));
            console.sent.println(REWARD.replace("REWARD", "UPGRADE"));
            assertEquals("강화할 카드를 고르는 중 (남은 시간 30초) · 아직: ts, jy", console.await("고르는 중"));
            console.sent.println("CHOICES kind=UPGRADE|options=c3:KONG,c7:GUARD");
            console.await("강화할 카드를 한 장 고르세요");
            assertEquals("  1. 3번 콩 → 콩 +1 (기력 1) - 피해 8", console.await("1. 3번"));
            assertEquals("  2. 7번 막기 → 막기 +1 (기력 1) - 보호막 9", console.await("2. 7번"));
            String help = console.await("명령 안내: pick");
            assertTrue(help.contains("pick <1~2> (목록 순서)"), help);
            assertTrue(help.contains("pick 3번"), help);
            console.type("pick 2"); // 숫자만 쓰면 목록 순서다.
            assertEquals("CHOOSE option=c7", console.received.readLine());
            console.type("pick c3");
            assertEquals("CHOOSE option=c3", console.received.readLine());
            console.type("pick 7번"); // "번"을 붙이면 카드번호다.
            assertEquals("CHOOSE option=c7", console.received.readLine());
            console.type("pick 7"); // 목록이 2개뿐이라 7은 선택번호로 거절되고 아무것도 보내지 않는다.
            console.await("1~2 중에서 고르거나 skip을 입력하세요");
            console.sent.println("RUN_LOG event=UPGRADE|target=jy|value=GUARD+");
            assertEquals("jy 카드 강화: 막기 +1", console.await("카드 강화"));
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 강화할_카드가_없으면_건너뛰기를_안내한다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.sent.println(REWARD.replace("REWARD", "UPGRADE"));
            console.sent.println("CHOICES kind=UPGRADE|options=");
            console.await("강화할 카드가 없습니다. pick skip으로 넘어가세요");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 손패의_강화_카드는_더하기와_강화_효과로_보인다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.sent.println("HAND cards=c3:KONG+,c5:GUARD");
            console.sent.println("BATTLE_STATE round=1|turn=jy|timeLeftMs=60000|result=ONGOING"
                    + "|monster=키메라:38:38:0:0:POUNCE"
                    + "|players=ts:USAGI:30:30:0:0:0:0:10:0:ALIVE,jy:CHIIKAWA:40:40:0:0:3:2:8:0:ALIVE"
                    + "|monsterKind=CHIMERA");
            assertEquals("3번 콩 +1 (기력 1) - 피해 8", console.await("3번 콩 +1"));
            assertEquals("5번 막기 (기력 1) - 보호막 6", console.await("5번 막기"));
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }

    @Test
    void 상점_서비스_명령을_서버에_보낸다() throws Exception {
        try (Console console = new Console()) {
            startRun(console);
            console.sent.println(REWARD.replace("REWARD", "SHOP"));
            console.sent.println("DECK cards=c3:KONG,c7:GUARD");
            console.sent.println("CHOICES kind=SHOP|options=r1:KONG|prices=15|gold=50|relic=RELIC_BELL");
            console.await("pick refresh");
            console.await("pick relic");
            for (String action : java.util.List.of("refresh", "heal", "relic")) {
                console.type("pick " + action);
                assertEquals("CHOOSE option=SHOP_" + action.toUpperCase(java.util.Locale.ROOT), console.received.readLine());
            }
            console.type("pick remove c3");
            assertEquals("CHOOSE option=SHOP_REMOVE_c3", console.received.readLine());
            console.type("pick remove 7");
            assertEquals("CHOOSE option=SHOP_REMOVE_c7", console.received.readLine());
            console.type("pick remove 3번");
            assertEquals("CHOOSE option=SHOP_REMOVE_c3", console.received.readLine());
            console.type("pick remove 9");
            console.await("덱에 있는 카드 번호를 입력하세요");
            console.type("deck");
            console.await("3번 콩");
            console.await("7번 막기");
            console.type("leave");
            assertEquals("LEAVE", console.received.readLine());
        }
    }
}
