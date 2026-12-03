package pl.finehomes.storage;

/** Błąd warstwy przechowywania danych. Nigdy nie prowadzi do usuwania zapisanych domów. */
public final class StorageException extends Exception {

    private static final long serialVersionUID = 1L;

    public StorageException(String message) {
        super(message);
    }

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
