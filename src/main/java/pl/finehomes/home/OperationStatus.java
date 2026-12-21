package pl.finehomes.home;

/** Wynik operacji na domach i udostępnieniach. Każdy status ma własny komunikat w messages.yml. */
public enum OperationStatus {
    SUCCESS,
    NAME_TOO_SHORT,
    NAME_TOO_LONG,
    NAME_INVALID,
    NAME_TAKEN,
    SAME_NAME,
    DESCRIPTION_TOO_LONG,
    DESCRIPTION_INVALID,
    SAME_DESCRIPTION,
    LIMIT_REACHED,
    CREATION_DISABLED,
    NOT_FOUND,
    BUSY,
    STORAGE_ERROR,
    SHARING_DISABLED,
    SHARE_SELF,
    ALREADY_SHARED,
    NOT_SHARED,
    SHARE_LIMIT
}
