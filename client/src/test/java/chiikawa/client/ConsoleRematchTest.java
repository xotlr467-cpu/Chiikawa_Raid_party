package chiikawa.client;

import chiikawa.client.ConsoleBattleTest.Console;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConsoleRematchTest {
    @Test void againAndReturnToLobbyUseSameConnectionAndAllowReady() throws Exception {
        try(var console=new Console()) {
            ConsoleRunTest.startRun(console);
            console.sent.println("RUN_STATE phase=DEFEAT|floor=1|node=1-1|path=1-1|options=|votes=|waiting=|timeLeftMs=0|totalRounds=3");
            console.await("패배…");
            console.type("again"); assertEquals("REMATCH",console.received.readLine());
            console.sent.println("REMATCH_STATE ready=jy|waiting=ts");
            console.await("다시 하기 대기: ts");
            console.sent.println("ROOM_STATE phase=WAITING|players=jy:CHIIKAWA:WAIT,ts:USAGI:WAIT|leader=jy");
            console.await("로비로 돌아왔습니다");
            console.type("ready"); assertEquals("READY",console.received.readLine());
            console.type("leave"); assertEquals("LEAVE",console.received.readLine());
        }
    }
}
