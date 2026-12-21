# Historia zmian

Format oparty na [Keep a Changelog](https://keepachangelog.com/pl/1.1.0/), wersje według [Semantic Versioning](https://semver.org/lang/pl/).

## [Nieopublikowane]

### Zmieniono
- Wydania: jeden release na wersję pluginu dla całego zakresu Minecrafta. Tytuł podaje zakres wersji, a opis zaczyna się od tabeli zgodności. Plik nazywa się `FineHomes-<wersja>.jar`.
- Workflow Wydanie publikuje release dopiero po kompilacji i testach na każdej wspieranej wersji API (wcześniej tylko na 26.1).
- Lista wspieranych wersji API jest w jednym miejscu (`paperApiVersions` w `gradle.properties`), wspólnym dla CI i Wydania.
- Obsługa wersji testowych (`v1.3.0-beta.1`) publikowanych jako pre-release.

## [1.1.0] - 2026-12-16

### Zmieniono
- Menu domów: "Zmień nazwę" i "Udostępnij graczowi" nie wklejają już komendy do czatu. Gracz wpisuje na czacie samą nową nazwę albo nick i akcja wykonuje się od razu. Wpis nie trafia na czat publiczny, `anuluj` przerywa, a oczekiwanie wygasa po 60 sekundach.

## [1.0.0] - 2026-12-04

Pierwsze wydanie.

### Dodano
- Domy graczy: `/sethome`, `/delhome`, `/home`, `/renhome`, `/homes` z aliasami `/sh`, `/dh`, `/h`, `/rh`.
- Teleportacja między światami i wymiarami (Overworld, Nether, End) z odliczaniem, anulowaniem po ruchu (obrót kamerą nie anuluje), obrażeniach i wyjściu z serwera oraz z cooldownem tylko po udanej teleportacji.
- Udostępnianie domów (`/sharehome`, `/unsharehome`) przypisane do UUID, także graczom offline. Właściciel widzi na liście, komu udostępnił dom, a odbiorca widzi dom z oznaczeniem `[shared]` i nickiem właściciela.
- Zapis `właściciel:nazwa` do jednoznacznego wskazania udostępnionego domu.
- Bezpieczne miejsce teleportacji: kontrola wnętrza bloków, przestrzeni nad głową, podłoża, lawy, ognia i pustki oraz szukanie najbliższego bezpiecznego miejsca w ograniczonym promieniu.
- Menu domów (`/homegui`) z paginacją, zarządzaniem domem i udostępnieniami.
- Limity domów z uprawnień `finehomes.limit.<liczba>`, `finehomes.limit.unlimited` i `finehomes.limit.bypass`.
- Ograniczenia światów (czarna lub biała lista) dla ustawiania domów i teleportacji.
- SQLite z migracjami schematu, automatycznymi kopiami zapasowymi i ręczną kopią (`/finehomes backup`).
- Pełna konfiguracja w `config.yml` i wszystkie teksty w `messages.yml` (MiniMessage, domyślnie po polsku), przeładowanie bez restartu (`/finehomes reload`).
- Lekkie, wyłączalne efekty: dźwięki, jednorazowe cząsteczki, pasek akcji, opcjonalny pasek bossa.
- Testy jednostkowe uruchamiane w GitHub Actions (API 26.1, 26.2 i 26.3).
