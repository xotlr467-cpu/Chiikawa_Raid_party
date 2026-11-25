package chiikawa.common.protocol;

/** 연결마다 주입 가능한 연결 확인 설정. 시간 단위는 밀리초다. */
public record HeartbeatSettings(long intervalMs, long timeoutMs) {
    public static final long INTERVAL_MS = 5_000;
    public static final long TIMEOUT_MS = 15_000;
    public static final HeartbeatSettings DEFAULT = new HeartbeatSettings(INTERVAL_MS, TIMEOUT_MS);

    public HeartbeatSettings {
        if (intervalMs <= 0 || timeoutMs <= intervalMs
                || timeoutMs > Long.MAX_VALUE / 1_000_000) {
            throw new IllegalArgumentException("0 < 간격 < 제한 시간이어야 합니다");
        }
    }
}
