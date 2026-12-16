package chiikawa.client.window;

import chiikawa.common.model.RunRegion;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RunRegionTest {
    @Test void everyRunRegionHasPackagedArtwork() {
        for (int floor = 1; floor <= 10; floor += 2) {
            var region = RunRegion.at(floor);
            assertEquals(region, RunRegion.at(floor + 1));
            assertNotNull(getClass().getResource("/" + region.background()));
            if (floor > 1) assertNotEquals(RunRegion.at(floor - 1), region);
        }
    }
}
