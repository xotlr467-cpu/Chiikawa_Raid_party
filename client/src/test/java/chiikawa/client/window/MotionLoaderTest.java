package chiikawa.client.window;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class MotionLoaderTest {
    private final Map<String, AtomicInteger> decoded = new ConcurrentHashMap<>();
    private final List<Runnable> queued = new ArrayList<>();

    private Optional<String> decode(String path) {
        decoded.computeIfAbsent(path, key -> new AtomicInteger()).incrementAndGet();
        return path.startsWith("missing") ? Optional.empty() : Optional.of("frames of " + path);
    }

    @Test void preloadRunsInTheBackgroundOnceAndGetReusesIt() {
        MotionLoader<String> loader = new MotionLoader<>(this::decode, queued::add);
        loader.preload("attack.gif");
        loader.preload("attack.gif");
        assertEquals(1, queued.size());
        assertTrue(decoded.isEmpty());
        queued.forEach(Runnable::run);
        assertEquals(Optional.of("frames of attack.gif"), loader.get("attack.gif"));
        assertEquals(Optional.of("frames of attack.gif"), loader.get("attack.gif"));
        assertEquals(1, decoded.get("attack.gif").get());
    }

    @Test void getBeforeTheBackgroundStartsDecodesNowAndTheQueuedJobDoesNothing() {
        MotionLoader<String> loader = new MotionLoader<>(this::decode, queued::add);
        loader.preload("hit.gif");
        assertEquals(Optional.of("frames of hit.gif"), loader.get("hit.gif"));
        queued.forEach(Runnable::run);
        assertEquals(1, decoded.get("hit.gif").get());
    }

    @Test void getWithoutPreloadDecodesOnTheCallingThread() {
        MotionLoader<String> loader = new MotionLoader<>(this::decode, queued::add);
        assertEquals(Optional.of("frames of idle.gif"), loader.get("idle.gif"));
        assertTrue(queued.isEmpty());
        assertEquals(1, decoded.get("idle.gif").get());
    }

    @Test void missingAndBrokenFilesAreRememberedAsEmpty() {
        MotionLoader<String> loader = new MotionLoader<>(path -> {
            decode(path);
            if (path.startsWith("broken")) throw new IllegalStateException("bad gif");
            return path.startsWith("missing") ? Optional.empty() : Optional.of(path);
        }, queued::add);
        assertEquals(Optional.empty(), loader.get("missing.gif"));
        assertEquals(Optional.empty(), loader.get("broken.gif"));
        assertEquals(Optional.empty(), loader.get("broken.gif"));
        assertEquals(1, decoded.get("broken.gif").get());
    }

    @Test void getWaitsForADecodeAlreadyRunningElsewhere() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Object result = new Object();
        MotionLoader<Object> loader = new MotionLoader<>(path -> {
            started.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            decoded.computeIfAbsent(path, key -> new AtomicInteger()).incrementAndGet();
            return Optional.of(result);
        }, job -> new Thread(job).start());
        loader.preload("attack.gif");
        assertTrue(started.await(5, TimeUnit.SECONDS));
        Thread releaser = new Thread(() -> {
            try {
                Thread.sleep(50);
            } catch (InterruptedException ignored) {
            }
            release.countDown();
        });
        releaser.start();
        assertSame(result, loader.get("attack.gif").orElseThrow());
        assertEquals(1, decoded.get("attack.gif").get());
    }
}
