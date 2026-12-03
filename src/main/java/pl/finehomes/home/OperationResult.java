package pl.finehomes.home;

import java.util.Objects;

/**
 * Wynik operacji: status i (przy sukcesie) zmieniony dom.
 *
 * @param status status operacji
 * @param value  wynik przy sukcesie, przy błędzie {@code null}
 * @param count  dodatkowa liczba zależna od operacji (np. liczba usuniętych udostępnień)
 */
public record OperationResult<T>(OperationStatus status, T value, int count) {

    public OperationResult {
        Objects.requireNonNull(status, "status");
    }

    public static <T> OperationResult<T> success(T value) {
        return new OperationResult<>(OperationStatus.SUCCESS, value, 0);
    }

    public static <T> OperationResult<T> success(T value, int count) {
        return new OperationResult<>(OperationStatus.SUCCESS, value, count);
    }

    public static <T> OperationResult<T> failure(OperationStatus status) {
        return new OperationResult<>(status, null, 0);
    }

    public boolean isSuccess() {
        return status == OperationStatus.SUCCESS;
    }
}
