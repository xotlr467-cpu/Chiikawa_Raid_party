package chiikawa.client;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ConsoleStatsTest {
    @Test void automaticTableStatsReplayHelpAndRematchClear() throws Exception {
        try (var console = new ConsoleBattleTest.Console()) {
            ConsoleRunTest.startRun(console);
            console.sent.println("RUN_STATS players=ts:LEFT:10:7:3:2:5:1,jy:ACTIVE:8:9:4:3:6:0|damageLeader=1|shieldLeader=2|healLeader=2");
            console.sent.println("RUN_STATE phase=DEFEAT|floor=1|node=1-1|path=1-1|options=|votes=|waiting=|timeLeftMs=0|totalRounds=3");
            console.await("이번 판 통계"); console.await("ts (나감) | 10 | 7 | 3 | 2 | 5 | 1");
            console.await("가장 많은 피해: ts");
            console.type("stats"); console.await("이번 판 통계"); console.await("jy | 8 | 9 | 4 | 3 | 6 | 0");
            console.type("help"); console.await("stats (통계 다시 보기)");
            console.type("again"); assertEquals("REMATCH", console.received.readLine());
            console.sent.println("ROOM_STATE phase=WAITING|players=jy:CHIIKAWA:WAIT|leader=jy"); console.await("로비로 돌아왔습니다");
            console.type("stats"); console.await("판이 끝난 뒤 통계를 볼 수 있습니다");
            console.type("leave"); assertEquals("LEAVE", console.received.readLine());
        }
    }
}
