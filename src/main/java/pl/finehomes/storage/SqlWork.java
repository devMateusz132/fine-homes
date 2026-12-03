package pl.finehomes.storage;

import java.sql.Connection;
import java.sql.SQLException;

/** Praca wykonywana na wątku bazy danych z dostępem do połączenia. */
@FunctionalInterface
public interface SqlWork<T> {

    T run(Connection connection) throws SQLException;
}
