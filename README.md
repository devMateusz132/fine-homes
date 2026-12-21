# Fine Homes

[![CI](https://github.com/devMateusz132/fine-homes/actions/workflows/ci.yml/badge.svg)](https://github.com/devMateusz132/fine-homes/actions/workflows/ci.yml)
[![Wydanie](https://img.shields.io/github/v/release/devMateusz132/fine-homes?label=wydanie)](https://github.com/devMateusz132/fine-homes/releases/latest)
[![Licencja: MIT](https://img.shields.io/badge/licencja-MIT-blue.svg)](LICENSE)

Plugin domów dla serwerów **Paper** i **Purpur 26.1-26.3**. Gracze zapisują domy, teleportują się do nich z każdego świata i wymiaru oraz udostępniają je znajomym. Właściciel zawsze widzi, komu udostępnił każdy dom, a odbiorca widzi cudze domy z oznaczeniem `[shared]`.

Plugin jest lekki: lista domów, podpowiedzi i teleportacja nie odpytują bazy danych, zapisy idą na osobnym wątku, a efekty teleportacji są krótkie i jednorazowe.

## Spis treści

- [Funkcje](#funkcje)
- [Wymagania i zgodność](#wymagania-i-zgodność)
- [Instalacja](#instalacja)
- [Komendy](#komendy)
- [Uprawnienia](#uprawnienia)
- [Lista domów /homes](#lista-domów-homes)
- [Teleportacja](#teleportacja)
- [Menu domów (GUI)](#menu-domów-gui)
- [Opis domu](#opis-domu)
- [PlaceholderAPI](#placeholderapi)
- [Konfiguracja](#konfiguracja)
- [Dane i kopie zapasowe](#dane-i-kopie-zapasowe)
- [Wydajność](#wydajność)
- [Kompilacja](#kompilacja)
- [Testy](#testy)
- [Przetestowane wersje](#przetestowane-wersje)
- [Wydawanie nowej wersji](#wydawanie-nowej-wersji)

## Funkcje

- Domy w dowolnym świecie i wymiarze (Overworld, Nether, End) z zapisanym kierunkiem patrzenia.
- Teleportacja między wymiarami z odliczaniem (domyślnie 3 s) i cooldownem (domyślnie 10 s).
- Anulowanie odliczania po ruchu (obrót kamerą nie anuluje), obrażeniach, śmierci i teleportacji innym sposobem.
- Bezpieczne miejsce: brak teleportacji do wnętrza bloków, lawy, ognia i nad pustkę. W razie potrzeby plugin szuka najbliższego bezpiecznego miejsca w małym promieniu.
- Udostępnianie domów przypisane do UUID (zmiana nicku nie psuje udostępnień), także graczom offline.
- Właściciel widzi nicki odbiorców przy każdym domu. Odbiorca widzi dom jako `Spawn [shared] - Właściciel: Steve`.
- Nazwy domów bez rozróżniania wielkości liter, unikalne w obrębie właściciela.
- Limity domów z uprawnień (`finehomes.limit.<liczba>`), także nielimitowane.
- Czarne lub białe listy światów dla ustawiania domów i teleportacji.
- Menu domów z paginacją, zarządzaniem domem i dostępem.
- Klikalne nazwy domów na czacie, inteligentne podpowiedzi Tab.
- Opisy domów widoczne w menu i na liście `/homes`.
- Placeholdery PlaceholderAPI (opcjonalnie).
- Wszystkie teksty w `messages.yml` (MiniMessage, domyślnie po polsku), przeładowanie bez restartu.
- SQLite z migracjami schematu i automatycznymi kopiami zapasowymi.

## Wymagania i zgodność

| Wymaganie | Wartość |
|---|---|
| Serwer | Paper albo Purpur 26.1, 26.2, 26.3 |
| Java | 25 |
| Minimalne API | 26.1 (`api-version: '26.1'`) |
| Zależności | brak (sterownik SQLite jest częścią Paper i Purpur) |
| Opcjonalnie | [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi) dla placeholderów `%finehomes_...%` |

Plugin używa wyłącznie oficjalnego API Paper/Bukkit, bez NMS.

## Instalacja

1. Pobierz `FineHomes-<wersja>.jar` z [najnowszego wydania](https://github.com/devMateusz132/fine-homes/releases/latest). Tytuł i tabela w opisie wydania podają, na których wersjach Minecrafta działa plik.
2. Wrzuć plik do folderu `plugins` serwera.
3. Uruchom serwer. Plugin utworzy `plugins/FineHomes/config.yml`, `messages.yml` i bazę `homes.db`.
4. Dostosuj ustawienia i wpisz `/finehomes reload`.

Przy aktualizacji wystarczy podmienić plik JAR. Nowe ustawienia i wiadomości zostaną dopisane do Twoich plików bez nadpisywania zmian, a baza danych przejdzie migrację (wcześniej powstanie jej kopia).

## Komendy

| Komenda | Alias | Działanie |
|---|---|---|
| `/sethome <nazwa>` | `/sh` | Tworzy dom w aktualnej lokalizacji |
| `/delhome <nazwa>` | `/dh` | Usuwa dom (razem z jego udostępnieniami) |
| `/home <nazwa>` | `/h` | Teleportuje do własnego lub udostępnionego domu |
| `/home <gracz>:<nazwa>` | `/h` | Wskazuje jednoznacznie dom innego gracza |
| `/renhome <stara> <nowa>` | `/rh` | Zmienia nazwę domu (lokalizacja i udostępnienia zostają) |
| `/homedesc <dom> [opis]` | `/hdesc` | Pokazuje, ustawia albo usuwa opis domu (`-` zamiast opisu usuwa go) |
| `/homes` | - | Lista własnych i udostępnionych domów |
| `/homes <gracz>` | - | Lista domów innego gracza (uprawnienie) |
| `/sharehome <dom> <gracz>` | - | Udostępnia dom graczowi |
| `/unsharehome <dom> <gracz>` | - | Odbiera graczowi dostęp |
| `/homegui` | `/hgui` | Menu domów |
| `/finehomes reload` | - | Przeładowuje `config.yml` i `messages.yml` |
| `/finehomes backup` | - | Tworzy kopię zapasową bazy |

`/home` bez argumentu teleportuje do domu, jeśli gracz ma dokładnie jeden. Administrator z odpowiednim uprawnieniem może zarządzać cudzymi domami przez zapis `gracz:nazwa`, np. `/delhome Steve:baza`.

## Uprawnienia

| Uprawnienie | Działanie | Domyślnie |
|---|---|---|
| `finehomes.sethome` | Tworzenie domów | wszyscy |
| `finehomes.delhome` | Usuwanie własnych domów | wszyscy |
| `finehomes.home` | Teleportacja do domów | wszyscy |
| `finehomes.rename` | Zmiana nazw domów | wszyscy |
| `finehomes.description` | Opisy domów (`/homedesc`, przycisk w menu) | wszyscy |
| `finehomes.homes` | Wyświetlanie własnych domów | wszyscy |
| `finehomes.share` | Udostępnianie domów | wszyscy |
| `finehomes.unshare` | Odbieranie udostępnienia | wszyscy |
| `finehomes.gui` | Menu domów | wszyscy |
| `finehomes.homes.others` | Wyświetlanie domów innych graczy | OP |
| `finehomes.limit.5` / `.10` / `.25` | Limit 5, 10 albo 25 domów (działa każda liczba, np. `finehomes.limit.40`) | nikt |
| `finehomes.limit.unlimited` | Nielimitowane domy | nikt |
| `finehomes.limit.bypass` | Omijanie limitu | OP |
| `finehomes.teleport.bypass` | Omijanie odliczania | OP |
| `finehomes.cooldown.bypass` | Omijanie cooldownu | OP |
| `finehomes.admin.reload` | `/finehomes reload` | OP |
| `finehomes.admin.backup` | `/finehomes backup` | OP |
| `finehomes.admin.delete` | Zarządzanie cudzymi domami (usuwanie, zmiana nazwy, odbieranie dostępu) | OP |
| `finehomes.admin.viewshares` | Podgląd wszystkich udostępnień | OP |
| `finehomes.admin.teleport` | Teleportacja do dowolnego domu | OP |

Grupy: `finehomes.user` (wszystkie podstawowe funkcje, domyślnie wszyscy), `finehomes.admin` (wszystkie uprawnienia administracyjne, domyślnie OP), `finehomes.*` (wszystko).

Gdy gracz ma kilka uprawnień limitujących, obowiązuje najwyższy limit. Bez żadnego z nich obowiązuje `limits.default` z konfiguracji (domyślnie 3). Uprawnienia są sprawdzane przy każdym użyciu komendy, a komendy bez uprawnień są ukryte na liście komend i w podpowiedziach gracza.

## Lista domów /homes

```
[Fine Homes] Twoje domy (3/5):
 • Baza (world) - Udostępniono: Alex, Steve
 • Farma (world_nether) - Udostępniono: Notch
 • Magazyn (world)
Udostępnione Tobie (2):
 • Spawn [shared] (world) - Właściciel: Steve
 • Farma [shared] (world) - Właściciel: Alex
Kliknij nazwę domu, aby się do niego przenieść.
```

- Domy nieudostępnione nie mają dodatkowych oznaczeń.
- Odbiorcy są pokazywani aktualnymi nickami (przypisanie do UUID, aktualizacja po zmianie nicku).
- `[shared]` to tylko oznaczenie. Do udostępnionego domu teleportujesz się samą nazwą (`/home Spawn`), a gdy kilku graczy udostępniło dom o tej samej nazwie, plugin poprosi o zapis `Steve:Spawn` i pokaże klikalne opcje.
- Odbiorca nie widzi, komu jeszcze właściciel udostępnił dom (chyba że ma `finehomes.admin.viewshares`).
- Kliknięcie nazwy domu uruchamia teleportację, a po najechaniu widać świat i współrzędne.

## Teleportacja

1. `/home` rozpoczyna odliczanie (komunikat, dźwięk, pasek akcji).
2. Ruch dalej niż `move-threshold` od miejsca startu, obrażenia, śmierć albo teleportacja innym sposobem anulują odliczanie. Obrót kamerą nie anuluje.
3. Tuż przed teleportacją plugin ponownie sprawdza, czy dom istnieje, czy gracz nadal ma dostęp i czy świat jest dostępny.
4. Jeśli zapisane miejsce jest niebezpieczne, plugin szuka bezpiecznego miejsca w promieniu `search-radius`. Ładowane są wyłącznie chunki z tego promienia (najwyżej 3 x 3 chunki).
5. Po udanej teleportacji zaczyna się cooldown. Anulowana albo nieudana teleportacja nie uruchamia cooldownu.
6. Gracz może mieć tylko jedną teleportację w toku.

## Menu domów (GUI)

`/homegui` (albo `/homes`, jeśli włączysz `gui.open-on-homes-command`):

- Własne domy (czerwone łóżko) i udostępnione (błękitne łóżko z oznaczeniem i właścicielem). Domy w niedostępnych światach mają osobną ikonę.
- Przy własnym domu: liczba odbiorców i (opcjonalnie) ich nicki.
- Lewy klik teleportuje, prawy klik otwiera zarządzanie domem: teleportacja, zmiana nazwy, udostępnienie, lista osób z dostępem (kliknięcie odbiera dostęp) i usunięcie z potwierdzeniem.
- Paginacja przy dużej liczbie domów. Przedmiotów z menu nie da się wyjąć.

## Opis domu

Każdy dom może mieć krótki opis (najwyżej 64 znaki), np. „farma żelaza, wejście od wschodu”.

- `/homedesc Baza farma żelaza` ustawia opis, `/homedesc Baza` go pokazuje, a `/homedesc Baza -` usuwa.
- W menu: prawy klik na domu, potem „Zmień opis”. Opis wpisujesz na czacie, tak samo jak nową nazwę.
- Opis widać w menu pod domem (także u gracza, któremu dom udostępniono) i po najechaniu na nazwę domu w `/homes`.
- Opis jest zwykłym tekstem: znaczniki formatowania nie działają i są pokazywane tak, jak je wpisano.

## PlaceholderAPI

Gdy na serwerze jest [PlaceholderAPI](https://modrinth.com/plugin/placeholderapi), Fine Homes sam rejestruje placeholdery. Bez niego plugin działa normalnie.

| Placeholder | Wartość |
|---|---|
| `%finehomes_count%` | Liczba własnych domów |
| `%finehomes_limit%` | Limit domów (`∞` bez limitu, `?` dla gracza offline) |
| `%finehomes_remaining%` | Ile domów gracz może jeszcze ustawić |
| `%finehomes_shared%` | Liczba domów udostępnionych graczowi przez innych |
| `%finehomes_shared_out%` | Liczba własnych domów udostępnionych komuś |
| `%finehomes_cooldown%` | Pozostały cooldown teleportacji w sekundach (0, gdy brak) |
| `%finehomes_homes%` | Nazwy własnych domów po przecinku |
| `%finehomes_home_<n>%` | Nazwa n-tego domu w kolejności alfabetycznej, np. `%finehomes_home_1%` |
| `%finehomes_description_<dom>%` | Opis własnego domu, np. `%finehomes_description_Baza%` |

Placeholdery czytają dane z pamięci, bez zapytań do bazy, i można ich bezpiecznie używać w tablicach wyników i na liście graczy odświeżanych poza głównym wątkiem.

## Konfiguracja

Pliki w `plugins/FineHomes/`:

- **`config.yml`** - wszystkie ustawienia z opisami: nazwa i prefix pluginu, limity, zasady nazw, udostępnianie (oznaczenie `[shared]`, pokazywanie właściciela i odbiorców), teleportacja (odliczanie, cooldown, anulowanie, próg ruchu), efekty, bezpieczne miejsce, ograniczenia światów, potwierdzanie usuwania, GUI i przechowywanie danych.
- **`messages.yml`** - wszystkie teksty w formacie [MiniMessage](https://docs.advntr.dev/minimessage/format). Własne style `<success>`, `<error>`, `<info>`, `<highlight>`, `<muted>` ustawisz w sekcji `styles`. Wiadomość zaczynająca się od `<no-prefix>` jest wysyłana bez prefixu, a pusta wiadomość nie jest wysyłana wcale.

Nazwy domów i nicki graczy są wstawiane do wiadomości jako zwykły tekst, więc gracz nie wstrzyknie przez nie formatowania ani klikalnych akcji.

Po zmianach wpisz `/finehomes reload`. Przeładowanie nie rusza domów ani udostępnień. Przy błędzie składni zostaje poprzednia konfiguracja, a błędne wartości są zastępowane domyślnymi z ostrzeżeniem w konsoli.

## Dane i kopie zapasowe

- Baza SQLite `plugins/FineHomes/homes.db` (tabele `homes`, `home_shares`, `players`). Domy i udostępnienia są przypisane do UUID.
- Usunięcie domu usuwa jego udostępnienia (klucz obcy z kaskadą).
- Migracje schematu przez `PRAGMA user_version`. Przed migracją istniejącej bazy powstaje kopia. Baza z nowszym schematem niż obsługiwany nie jest ruszana.
- Uszkodzone wiersze są pomijane przy odczycie, ale nigdy nie są usuwane.
- Kopie zapasowe (`VACUUM INTO`) w `plugins/FineHomes/backups`, domyślnie co 6 godzin, 10 ostatnich.
- Dom w świecie, którego już nie ma, zostaje w bazie i na liście (z oznaczeniem niedostępnego świata), ale teleportacja do niego jest blokowana z komunikatem.

## Wydajność

- Wszystkie domy i udostępnienia są w pamięci. Lista, podpowiedzi Tab, GUI i teleportacja nie wykonują zapytań do bazy.
- Zapisy wykonuje jeden wątek bazy danych, więc główny wątek serwera nigdy nie czeka na dysk, a zapisy nie konkurują ze sobą.
- Pamięć zmienia się dopiero po udanym zapisie, więc gracz nigdy nie zobaczy sukcesu zmiany, której nie ma w bazie.
- Przy wyłączaniu serwera wszystkie oczekujące zapisy są dokańczane przed zamknięciem bazy.
- Zdarzenia ruchu kończą się na jednym sprawdzeniu, gdy nikt nie odlicza teleportacji.
- Odliczanie aktualizuje pasek akcji raz na sekundę. Cząsteczki są jednorazowe (start i przybycie) i oszczędne, pasek bossa jest domyślnie wyłączony.
- Szukanie bezpiecznego miejsca ładuje asynchronicznie tylko chunki z ograniczonego promienia.

## Kompilacja

Wymagana Java 25 (Gradle pobierze ją sam przez toolchain, jeśli jej nie masz).

```bash
./gradlew clean build
```

Gotowy plugin: `build/libs/FineHomes.jar`. Polecenie uruchamia też testy jednostkowe. W systemie Windows użyj `gradlew.bat clean build`.

## Testy

1. **Testy jednostkowe** (`./gradlew test`): walidacja nazw, limity, rozpoznawanie domów (`gracz:nazwa`, niejednoznaczne nazwy, brak dostępu), zarządzanie domami i udostępnieniami na prawdziwej bazie SQLite, trwałość po ponownym otwarciu bazy, migracje, kopie zapasowe, cooldown, konfiguracja, wiadomości (komplet kluczy, ochrona przed wstrzyknięciem formatowania, prefix) i `plugin.yml`.
GitHub Actions uruchamia testy jednostkowe przy każdym pushu i przed każdym wydaniem, na API 26.1, 26.2 i 26.3.

Przed wydaniem 1.0.0 plugin przeszedł też testy na prawdziwych serwerach. Ich narzędzia nie są częścią repozytorium:

2. **Test na prawdziwym serwerze**: rejestracja komend, aliasów i uprawnień, przeładowanie z konsoli, domy i udostępnienia, bezpieczne miejsce (lawa, wnętrze bloków, pustka w Endzie), teleportacja Overworld - Nether - End, nieistniejący świat, kopia zapasowa, a po restarcie serwera trwałość domów, udostępnień i nicków.
3. **Test z botami** (mineflayer): dwóch graczy wykonuje komendy jak prawdziwi gracze. Sprawdzane są tworzenie domów, limity, aliasy, `/homes` z odbiorcami i `[shared]`, podpowiedzi Tab, odliczanie, anulowanie ruchem i obrażeniami, obrót kamerą, cooldown i jego omijanie, jedna teleportacja naraz, teleportacja między wymiarami, zmiana nazwy, odbieranie dostępu, usuwanie z udostępnieniami, uprawnienia i ukrywanie komend, GUI oraz udostępnianie graczowi offline.

Testy 2 i 3 objęły każdą wspieraną wersję Paper i Purpur. Na serwerach 26.2 i 26.3 boty (klient 26.1) łączyły się przez ViaVersion z ViaBackwards (szczegóły w sekcji niżej).

## Przetestowane wersje

Wynik dla wersji 1.0.0 (GitHub Actions, Ubuntu, Java 25):

| Serwer | Build | Serwer: smoke test (79 sprawdzeń) | Restart: trwałość danych (9 sprawdzeń) | Boty: prawdziwi gracze (59 sprawdzeń) |
|---|---|---|---|---|
| Paper 26.1.1 | 29 | zaliczony | zaliczony | zaliczony |
| Paper 26.1.2 | 74 | zaliczony | zaliczony | zaliczony |
| Paper 26.2 | 135 | zaliczony | zaliczony | zaliczony (przez ViaBackwards) |
| Paper 26.3 | 273 | zaliczony | zaliczony | pominięty * |
| Purpur 26.1.2 | 2592 | zaliczony | zaliczony | zaliczony |
| Purpur 26.2 | 2633 | zaliczony | zaliczony | zaliczony (przez ViaBackwards) |
| Purpur 26.3 | 2661 | zaliczony | zaliczony | pominięty * |

Kompilacja i testy jednostkowe przechodzą na API 26.1.2, 26.2 i 26.3, bez ostrzeżeń kompilatora.

\* Biblioteka botów (mineflayer) obsługuje klienta do 26.1, a na nowszych serwerach boty łączą się przez ViaBackwards. Na 26.3 obecna wersja ViaBackwards (5.12.4-SNAPSHOT) uszkadza pakiety ruchu klienta 26.1 i serwer rozłącza bota (`invalid_player_movement`) przy pierwszym ruchu, zanim zadziała jakikolwiek plugin. Dlatego test z botami na 26.3 jest oznaczony jako pominięty, a nie zaliczony. Fine Homes na 26.3 przeszedł pełny smoke test na prawdziwym serwerze: komendy, uprawnienia, domy, udostępnienia, bezpieczne miejsca, teleportację między Overworld, Netherem i Endem oraz trwałość danych po restarcie.

## Wydawanie nowej wersji

1. Zmień `version` w `gradle.properties` i dopisz sekcję w `CHANGELOG.md`.
2. Utwórz i wypchnij tag:
   ```bash
   git tag -a v1.0.1 -m "Fine Homes 1.0.1"
   git push origin v1.0.1
   ```
3. Workflow **Wydanie** sprawdzi zgodność tagu z `version`, skompiluje plugin i uruchomi testy jednostkowe na każdej wersji API z `paperApiVersions`. Dopiero gdy wszystkie przejdą, opublikuje jeden release z plikiem `FineHomes-<wersja>.jar` i jego sumą SHA-256.

Jeden release to jedna wersja pluginu dla całego wspieranego zakresu Minecrafta. Tytuł wydania podaje zakres, np. „Fine Homes 1.2.0 (Minecraft 26.1-26.3)”, a opis zaczyna się od tabeli wersji, po której idzie sekcja z `CHANGELOG.md` (bez niej wydanie się nie opublikuje).

**Wersje Minecrafta** ustawiasz w jednym miejscu, `paperApiVersions` w `gradle.properties`. Korzystają z niego CI i Wydanie:
- **Nowa wersja** (np. 26.4): dopisz jej API na końcu listy. Od następnego wydania trafi do testów, tytułu i tabeli.
- **Porzucenie najstarszej wersji**: usuń ją z listy i ustaw `paperApiVersion` oraz `api-version` w `plugin.yml` na nową najstarszą. Starsze wydania zostają na GitHubie jako archiwum dla tej wersji.
- Opublikowanych wydań nie nadpisujesz. Poprawka to nowa wersja PATCH, np. 1.2.1.

**Wersje testowe**: `version=1.3.0-beta.1` i tag `v1.3.0-beta.1`. Wydanie dostaje oznaczenie pre-release i nie zmienia „Latest”.

## Licencja

[MIT](LICENSE)
