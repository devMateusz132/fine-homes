package pl.finehomes.storage;

import pl.finehomes.model.Home;
import pl.finehomes.model.KnownPlayer;

import java.util.List;

/**
 * Dane wczytane z bazy przy starcie.
 *
 * @param homes       domy wraz z udostępnieniami
 * @param players     znani gracze (UUID i ostatni nick)
 * @param shareCount  liczba wczytanych udostępnień
 * @param skippedRows liczba uszkodzonych wierszy pominiętych przy odczycie (nie są usuwane z bazy)
 */
public record StoredData(List<Home> homes, List<KnownPlayer> players, int shareCount, int skippedRows) {

    public StoredData {
        homes = List.copyOf(homes);
        players = List.copyOf(players);
    }
}
