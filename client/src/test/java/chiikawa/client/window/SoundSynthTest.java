package chiikawa.client.window;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 만든 소리가 늘 같고, 짧고, 여유 있게 작으며, 앞뒤에 딸깍 소리가 없는지 본다. 소리 장치는 쓰지 않는다. */
class SoundSynthTest {
    @Test void everyCueIsDeterministicShortAndHasHeadroom() {
        for (SoundCue cue : SoundCue.values()) {
            short[] samples = SoundSynth.render(cue);
            assertArrayEquals(samples, SoundSynth.render(cue), cue.name());
            assertTrue(cue.seconds() <= 1.5, cue.name());
            assertEquals(Math.round(cue.seconds() * SoundSynth.SAMPLE_RATE), samples.length, cue.name());
            int peak = 0;
            for (short sample : samples) peak = Math.max(peak, Math.abs(sample));
            assertTrue(peak <= Short.MAX_VALUE / 2 + 1, cue + " peak " + peak);
            assertTrue(peak >= Short.MAX_VALUE / 5, cue + " is audible");
            assertTrue(Math.abs(samples[0]) < 200, cue + " starts softly");
            assertEquals(0, samples[samples.length - 1], cue + " ends at silence");
        }
    }

    @Test void interfaceSoundsAreQuieterAndShorterThanOutcomes() {
        assertTrue(SoundCue.TAP.level() < SoundCue.RUN_VICTORY.level());
        assertTrue(SoundCue.TAP.seconds() < 0.1);
        for (SoundCue cue : SoundCue.values()) assertTrue(cue.level() <= 0.5, cue.name());
    }

    @Test void cuesAreDistinct() {
        Set<Integer> shapes = new HashSet<>();
        for (SoundCue cue : SoundCue.values()) shapes.add(Arrays.hashCode(SoundSynth.render(cue)));
        assertEquals(SoundCue.values().length, shapes.size());
    }

    @Test void wavIsReadableAndMatchesPcm() throws Exception {
        for (SoundCue cue : SoundCue.values()) {
            byte[] wav = SoundSynth.wav(cue);
            try (AudioInputStream stream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(wav))) {
                assertTrue(stream.getFormat().matches(SoundSynth.FORMAT), cue.name());
                assertArrayEquals(SoundSynth.pcm(SoundSynth.render(cue)), stream.readAllBytes(), cue.name());
            }
        }
    }

    @Test void closedPlayerIgnoresRequestsWithoutAudioDevice() {
        GameAudio audio = new GameAudio();
        audio.close();
        assertDoesNotThrow(() -> audio.play(SoundCue.TAP));
        assertDoesNotThrow(audio::close);
    }
}
