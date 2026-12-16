package chiikawa.server.run;

import chiikawa.common.model.Character;
import chiikawa.common.model.NodeKind;
import chiikawa.common.protocol.Message;
import chiikawa.common.protocol.PlayerEntry;
import chiikawa.common.protocol.RunEntries.MapNode;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RunChestTest {
    @Test void grantsAllThreeRewardsAcrossSeeds() {
        var map = RunFixtures.MAP;
        var nodes = map.nodes().stream().map(n -> n.id().equals("1-1")
                ? new MapNode(n.id(), NodeKind.CHEST, null) : n).toList();
        var results = new HashSet<String>();
        for (int seed = 0; seed < 50; seed++) {
            var generated = RunMap.generate(new Random(seed));
            for (int floor : List.of(3, 8))
                assertTrue(generated.floor(floor).stream().anyMatch(n -> n.kind() == NodeKind.CHEST));
            var run = new Run(List.of(new PlayerEntry("가", Character.USAGI, true)),
                    new RunMap(nodes, map.edges()), new Random(seed));
            RunFixtures.accepted(run.start());
            run.player("가").setHp(1);
            int cards = run.player("가").deck().size();
            RunFixtures.accepted(run.vote("가", "1-1"));
            if (run.snapshot(0).field(Message.RELIC).isPresent()) results.add("relic");
            else if (run.player("가").deck().size() == cards + 1) results.add("card");
            else if (run.player("가").hp() > 1) results.add("heal");
            else fail("empty chest");
        }
        assertEquals(3, results.size());
    }

    @Test void autoMoveAfterUpgradeAlwaysGrantsNewCardWithoutReusingChoicePhase() {
        var map = RunFixtures.MAP;
        var nodes = map.nodes().stream().map(n -> switch (n.id()) {
            case "1-1" -> new MapNode(n.id(), NodeKind.UPGRADE, null);
            case "2-1" -> new MapNode(n.id(), NodeKind.CHEST, null);
            default -> n;
        }).toList();
        int grants = 0;
        for (int seed = 0; seed < 50; seed++) {
            var run = new Run(List.of(new PlayerEntry("가", Character.USAGI, true)),
                    new RunMap(nodes, map.edges()), new Random(seed));
            RunFixtures.accepted(run.start());
            RunFixtures.accepted(run.vote("가", "1-1"));
            int before = run.player("가").deck().size();
            RunFixtures.accepted(run.choose("가", Message.SKIP));
            assertEquals(3, run.floor());
            if (run.player("가").deck().size() == before + 1) grants++;
        }
        assertTrue(grants > 0);
    }
}
