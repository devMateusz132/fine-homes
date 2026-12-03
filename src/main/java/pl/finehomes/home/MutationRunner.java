package pl.finehomes.home;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * Wspólny przebieg zmiany danych: blokada właściciela, zapis w bazie na osobnym wątku,
 * a po potwierdzeniu zapisu aktualizacja pamięci na głównym wątku.
 *
 * <p>Pamięć zmienia się dopiero po udanym zapisie, więc gracz nigdy nie zobaczy
 * komunikatu o sukcesie dla zmiany, która nie trafiła do bazy.</p>
 */
final class MutationRunner {

    private final OwnerLocks locks;
    private final Executor mainThread;

    MutationRunner(OwnerLocks locks, Executor mainThread) {
        this.locks = locks;
        this.mainThread = mainThread;
    }

    static <T> CompletableFuture<OperationResult<T>> done(OperationResult<T> result) {
        return CompletableFuture.completedFuture(result);
    }

    static <T> CompletableFuture<OperationResult<T>> fail(OperationStatus status) {
        return CompletableFuture.completedFuture(OperationResult.failure(status));
    }

    /**
     * @param owner     właściciel blokowany na czas zapisu (blokada musi być już założona)
     * @param write     zapis w bazie
     * @param onSuccess aktualizacja pamięci po zapisie (główny wątek)
     */
    <S, R> CompletableFuture<OperationResult<R>> afterWrite(UUID owner, CompletableFuture<S> write,
                                                           Function<S, OperationResult<R>> onSuccess) {
        CompletableFuture<OperationResult<R>> result = new CompletableFuture<>();
        write.whenCompleteAsync((value, error) -> {
            locks.unlock(owner);
            if (error != null) {
                result.complete(OperationResult.failure(OperationStatus.STORAGE_ERROR));
                return;
            }
            try {
                result.complete(onSuccess.apply(value));
            } catch (RuntimeException failure) {
                result.completeExceptionally(failure);
            }
        }, mainThread);
        return result;
    }

    boolean tryLock(UUID owner) {
        return locks.tryLock(owner);
    }
}
