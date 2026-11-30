package chiikawa.client.window;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.function.Function;

/**
 * GIF 모션을 한 번만 풀어 읽고 기억한다. 미리 읽기({@link #preload})는 화면 밖 작업 줄에서 하고,
 * 화면이 바로 필요로 하면({@link #get}) 아직 시작하지 않은 일은 그 자리에서 하고 이미 하는 중인 일은 끝나기를 기다린다.
 * <p>
 * GIF를 처음 재생할 때 화면 스레드에서 풀어 읽으면 0.15~0.3초씩 멈춰, 같이 재생 중인 다른 모션(몬스터의 첫 공격 등)이
 * 그만큼 건너뛰어 보인다. 그림 칸을 만들 때 미리 읽어 두면 첫 재생에도 멈추지 않는다.
 *
 * @param <T> 풀어 읽은 결과
 */
final class MotionLoader<T> {
    private final Map<String, FutureTask<Optional<T>>> tasks = new ConcurrentHashMap<>();
    private final Function<String, Optional<T>> decoder;
    private final Executor background;

    MotionLoader(Function<String, Optional<T>> decoder, Executor background) {
        this.decoder = decoder;
        this.background = background;
    }

    /** 아직 읽지 않은 모션을 화면 밖에서 읽기 시작한다. 이미 읽었거나 읽는 중이면 아무것도 하지 않는다. */
    void preload(String resource) {
        boolean[] created = new boolean[1];
        FutureTask<Optional<T>> task = tasks.computeIfAbsent(resource, path -> {
            created[0] = true;
            return task(path);
        });
        if (created[0]) background.execute(task);
    }

    /** 모션을 돌려준다. 미리 읽기가 시작 전이면 지금 이 스레드에서 읽고, 읽는 중이면 끝날 때까지 기다린다. */
    Optional<T> get(String resource) {
        FutureTask<Optional<T>> task = tasks.computeIfAbsent(resource, this::task);
        // FutureTask.run은 이미 끝났거나 다른 스레드가 하는 중이면 바로 돌아온다.
        task.run();
        try {
            return task.get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException exception) {
            return Optional.empty();
        }
    }

    private FutureTask<Optional<T>> task(String resource) {
        return new FutureTask<>(() -> {
            try {
                return decoder.apply(resource);
            } catch (RuntimeException exception) {
                return Optional.empty();
            }
        });
    }
}
