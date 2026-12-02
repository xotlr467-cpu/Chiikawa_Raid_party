package chiikawa.client.window;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import javax.sound.sampled.AudioFormat;

/**
 * 효과음을 숫자 계산으로 만든다. 같은 소리 종류는 언제나 같은 PCM을 낸다(잡음도 고정 씨앗).
 * 소리 장치를 쓰지 않으므로 화면·장치 없이도 시험할 수 있다.
 */
final class SoundSynth {
    static final float SAMPLE_RATE = 22050f;
    /** 16비트 부호 있는 한 채널, 작은 끝(little-endian). */
    static final AudioFormat FORMAT = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
    /** 앞뒤를 부드럽게 열고 닫아 딸깍 소리를 막는다. */
    private static final double FADE_IN = 0.002;
    private static final double FADE_OUT = 0.012;

    private enum Wave { SINE, TRIANGLE, SOFT_SQUARE }

    private SoundSynth() {}

    /** 소리 하나의 16비트 표본. */
    static short[] render(SoundCue cue) {
        double[] out = new double[(int) Math.round(cue.seconds() * SAMPLE_RATE)];
        switch (cue) {
            case TAP -> marimba(out, 0, 880, 0.05, 1);
            case CARD -> {
                // 종이를 휙 넘기는 소리: 높은 쪽만 남긴 잡음 + 아주 작은 퉁김.
                noise(out, 0, 0.13, 0.55, true, 0.012, 0.04, 0.9, 11);
                note(out, 0.02, 0.12, 660, 990, Wave.TRIANGLE, 0.004, 0.035, 0.35);
            }
            case HIT -> {
                // 몬스터가 맞음: 음높이가 빨리 떨어지는 북 + 짧은 타격 잡음.
                note(out, 0, 0.18, 240, 85, Wave.SINE, 0.002, 0.06, 1);
                noise(out, 0, 0.03, 0.35, true, 0.001, 0.008, 0.6, 23);
            }
            case HURT -> {
                // 아군이 맞음: 더 낮고 부드러운 쿵. 높은 잡음이 없다.
                note(out, 0, 0.24, 150, 60, Wave.SINE, 0.006, 0.09, 1);
                note(out, 0, 0.20, 75, 45, Wave.TRIANGLE, 0.01, 0.08, 0.5);
                noise(out, 0, 0.08, 0.08, false, 0.004, 0.03, 0.35, 37);
            }
            case HEAL -> {
                bell(out, 0.00, 784, 0.07, 0.8);
                bell(out, 0.08, 988, 0.07, 0.8);
                bell(out, 0.16, 1319, 0.12, 0.9);
            }
            case SHIELD -> {
                note(out, 0, 0.06, 300, 220, Wave.SINE, 0.002, 0.02, 0.5);
                note(out, 0.01, 0.31, 1180, 1180, Wave.TRIANGLE, 0.002, 0.11, 0.6);
                note(out, 0.01, 0.25, 1770, 1770, Wave.SINE, 0.002, 0.06, 0.3);
            }
            case TURN -> {
                bell(out, 0.00, 784, 0.12, 0.9);
                bell(out, 0.13, 1047, 0.18, 1);
            }
            case ERROR -> {
                note(out, 0.00, 0.09, 330, 300, Wave.SOFT_SQUARE, 0.004, 0.04, 0.8);
                note(out, 0.11, 0.11, 247, 220, Wave.SOFT_SQUARE, 0.004, 0.05, 0.8);
            }
            case JOIN -> {
                marimba(out, 0.00, 523, 0.12, 0.8);
                marimba(out, 0.09, 659, 0.12, 0.8);
                marimba(out, 0.18, 784, 0.20, 1);
            }
            case BATTLE_START -> {
                note(out, 0.00, 0.16, 160, 90, Wave.SINE, 0.002, 0.06, 1);
                note(out, 0.12, 0.16, 200, 110, Wave.SINE, 0.002, 0.06, 1);
                marimba(out, 0.24, 523, 0.06, 0.5);
                marimba(out, 0.31, 784, 0.10, 0.6);
            }
            case BATTLE_WIN -> {
                double[] notes = {523, 659, 784, 1047};
                for (int i = 0; i < notes.length; i++) {
                    boolean last = i == notes.length - 1;
                    marimba(out, i * 0.09, notes[i], last ? 0.25 : 0.08, last ? 1 : 0.8);
                }
            }
            case RUN_VICTORY -> {
                double[] notes = {523, 659, 784};
                for (int i = 0; i < notes.length; i++) marimba(out, i * 0.11, notes[i], 0.10, 0.8);
                for (double chord : new double[] {1047, 1319, 1568}) bell(out, 0.36, chord, 0.40, 0.6);
                marimba(out, 0.36, 523, 0.35, 0.6);
            }
            case RUN_DEFEAT -> {
                note(out, 0.00, 0.30, 392, 392, Wave.TRIANGLE, 0.02, 0.16, 0.8);
                note(out, 0.25, 0.30, 311, 311, Wave.TRIANGLE, 0.02, 0.16, 0.8);
                // 마지막 음은 살짝 어긋난 두 음을 겹쳐 느리게 일렁이며 사라진다.
                note(out, 0.50, 0.60, 262, 255, Wave.TRIANGLE, 0.03, 0.28, 0.8);
                note(out, 0.50, 0.60, 261, 254, Wave.SINE, 0.03, 0.28, 0.5);
            }
        }
        return finish(out, cue.level());
    }

    /** WAV 파일 내용. 시험과 소리 확인용이다. */
    static byte[] wav(SoundCue cue) {
        byte[] pcm = pcm(render(cue));
        ByteBuffer buffer = ByteBuffer.allocate(44 + pcm.length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + pcm.length)
                .put("WAVE".getBytes(StandardCharsets.US_ASCII))
                .put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt((int) SAMPLE_RATE).putInt((int) SAMPLE_RATE * 2)
                .putShort((short) 2).putShort((short) 16)
                .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(pcm.length)
                .put(pcm);
        return buffer.array();
    }

    /** 장치에 넘길 PCM 바이트(FORMAT). */
    static byte[] pcm(short[] samples) {
        byte[] bytes = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            bytes[2 * i] = (byte) samples[i];
            bytes[2 * i + 1] = (byte) (samples[i] >> 8);
        }
        return bytes;
    }

    /** 나무 실로폰: 기본음 + 빨리 사라지는 4배 가까운 배음. */
    private static void marimba(double[] out, double start, double freq, double decay, double gain) {
        note(out, start, decay * 5, freq, freq, Wave.SINE, 0.002, decay, gain);
        note(out, start, decay * 2, freq * 3.93, freq * 3.93, Wave.SINE, 0.001, decay / 4, gain * 0.22);
    }

    /** 작은 종: 기본음 + 정수배가 아닌 배음 두 개. */
    private static void bell(double[] out, double start, double freq, double decay, double gain) {
        note(out, start, decay * 5, freq, freq, Wave.SINE, 0.003, decay, gain);
        note(out, start, decay * 3, freq * 2.76, freq * 2.76, Wave.SINE, 0.002, decay / 2.5, gain * 0.28);
        note(out, start, decay * 2, freq * 5.40, freq * 5.40, Wave.SINE, 0.001, decay / 5, gain * 0.12);
    }

    /**
     * 음 하나를 더한다. 음높이는 duration 동안 freq에서 endFreq로 지수적으로 미끄러지고,
     * 크기는 attack 동안 오른 뒤 decay(시간 상수)로 줄며 끝 10ms에서 0이 된다.
     */
    private static void note(double[] out, double start, double duration, double freq, double endFreq,
                             Wave wave, double attack, double decay, double gain) {
        int first = (int) Math.round(start * SAMPLE_RATE);
        int count = Math.min((int) Math.round(duration * SAMPLE_RATE), out.length - first);
        double phase = 0;
        for (int i = 0; i < count; i++) {
            double t = i / SAMPLE_RATE;
            double f = freq * Math.pow(endFreq / freq, t / duration);
            phase += 2 * Math.PI * f / SAMPLE_RATE;
            double value = switch (wave) {
                case SINE -> Math.sin(phase);
                case TRIANGLE -> 2 / Math.PI * Math.asin(Math.sin(phase));
                case SOFT_SQUARE -> Math.tanh(2.5 * Math.sin(phase)) / Math.tanh(2.5);
            };
            out[first + i] += gain * value * envelope(t, duration, attack, decay);
        }
    }

    /** 고정 씨앗 잡음. bright이면 높은 쪽만, 아니면 smooth(0~1, 작을수록 낮게)로 거른 낮은 쪽만 남긴다. */
    private static void noise(double[] out, double start, double duration, double smooth, boolean bright,
                              double attack, double decay, double gain, long seed) {
        int first = (int) Math.round(start * SAMPLE_RATE);
        int count = Math.min((int) Math.round(duration * SAMPLE_RATE), out.length - first);
        long state = seed;
        double low = 0;
        for (int i = 0; i < count; i++) {
            state = state * 6364136223846793005L + 1442695040888963407L;
            double white = ((state >>> 11) * 0x1.0p-53) * 2 - 1;
            low += smooth * (white - low);
            double value = bright ? white - low : low;
            out[first + i] += gain * value * envelope(i / SAMPLE_RATE, duration, attack, decay);
        }
    }

    private static double envelope(double t, double duration, double attack, double decay) {
        double rise = attack <= 0 ? 1 : Math.min(1, t / attack);
        double tail = Math.min(1, Math.max(0, (duration - t) / 0.01));
        return rise * Math.exp(-Math.max(0, t - attack) / decay) * tail;
    }

    /** 가장 큰 값을 level에 맞추고 앞뒤를 부드럽게 한 뒤 16비트로 바꾼다. */
    private static short[] finish(double[] out, double level) {
        double peak = 0;
        for (double value : out) peak = Math.max(peak, Math.abs(value));
        double scale = peak == 0 ? 0 : level / peak;
        double fadeIn = FADE_IN * SAMPLE_RATE;
        double fadeOut = FADE_OUT * SAMPLE_RATE;
        short[] samples = new short[out.length];
        for (int i = 0; i < out.length; i++) {
            double edge = Math.max(0, Math.min(1, Math.min(i / fadeIn, (out.length - 1 - i) / fadeOut)));
            double value = Math.max(-1, Math.min(1, out[i] * scale * edge));
            samples[i] = (short) Math.round(value * Short.MAX_VALUE);
        }
        return samples;
    }
}
