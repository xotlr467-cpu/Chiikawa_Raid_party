package chiikawa.client.window;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;

/**
 * 효과음 재생. 소리 장치 일은 전용 스레드 하나가 맡아 화면 스레드를 막지 않는다.
 * 소리 장치가 없거나 열 수 없으면 아무 말 없이 소리만 끈다. 게임 상태는 읽지도 바꾸지도 않는다.
 */
final class GameAudio implements AutoCloseable {
    /** 같은 소리가 이보다 빨리 거듭 오면 한 번만 낸다(메시지 여러 개가 한꺼번에 올 때). */
    static final long REPEAT_GAP_NANOS = TimeUnit.MILLISECONDS.toNanos(90);

    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "효과음");
        thread.setDaemon(true);
        return thread;
    });
    /** 전용 스레드에서만 쓴다. */
    private final Map<SoundCue, Clip> clips = new EnumMap<>(SoundCue.class);
    private boolean loaded;
    private volatile boolean unavailable;
    /** stopAll마다 늘어난다. 그 전에 줄 선 소리는 내지 않는다. */
    private final AtomicLong generation = new AtomicLong();
    /** 화면 스레드에서만 쓴다. */
    private final Map<SoundCue, Long> lastPlayed = new EnumMap<>(SoundCue.class);
    private boolean closed;

    /** 첫 소리가 늦지 않게 미리 만들어 둔다. */
    void prepare() {
        submit(this::load);
    }

    void play(SoundCue cue) {
        if (closed || unavailable) return;
        long now = System.nanoTime();
        Long last = lastPlayed.get(cue);
        if (last != null && now - last < REPEAT_GAP_NANOS) return;
        lastPlayed.put(cue, now);
        long requested = generation.get();
        submit(() -> {
            if (requested != generation.get()) return;
            load();
            // 처음 만드는 동안 소리를 껐을 수 있으므로 다시 확인한다.
            if (requested != generation.get()) return;
            Clip clip = clips.get(cue);
            if (clip == null) return;
            clip.stop();
            clip.flush();
            clip.setFramePosition(0);
            clip.start();
        });
    }

    /** 나고 있는 소리와 줄 선 소리를 바로 멈춘다(소리 끄기). */
    void stopAll() {
        generation.incrementAndGet();
        lastPlayed.clear();
        submit(() -> clips.values().forEach(clip -> {
            clip.stop();
            clip.flush();
        }));
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        generation.incrementAndGet();
        submit(this::closeClips);
        worker.shutdown();
        try {
            worker.awaitTermination(500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private void load() {
        if (loaded) return;
        loaded = true;
        try {
            for (SoundCue cue : SoundCue.values()) {
                byte[] pcm = SoundSynth.pcm(SoundSynth.render(cue));
                Clip clip = AudioSystem.getClip();
                clips.put(cue, clip);
                clip.open(SoundSynth.FORMAT, pcm, 0, pcm.length);
            }
        } catch (Exception | LinkageError exception) {
            // 소리 장치 없음·사용 중·지원하지 않는 형식. 게임은 소리 없이 그대로 한다.
            unavailable = true;
            closeClips();
        }
    }

    private void closeClips() {
        for (Clip clip : clips.values()) {
            try {
                clip.close();
            } catch (RuntimeException ignored) {
                // 닫는 중 실패는 무시한다.
            }
        }
        clips.clear();
    }

    private void submit(Runnable task) {
        try {
            worker.execute(() -> {
                try {
                    task.run();
                } catch (RuntimeException | LinkageError exception) {
                    unavailable = true;
                }
            });
        } catch (RejectedExecutionException ignored) {
            // 이미 닫혔다.
        }
    }
}
