#!/usr/bin/env bash
# Test zgodności Fine Homes na prawdziwym serwerze Paper albo Purpur.
#
#   1. Smoke test, faza 1: komendy, uprawnienia, konfiguracja, domy, udostępnienia,
#      bezpieczne miejsce, teleportacja Overworld/Nether/End, nieistniejący świat, kopia zapasowa.
#   2. Smoke test, faza 2: ponowne uruchomienie serwera i sprawdzenie trwałości danych.
#   3. Test z botami (mineflayer): dwóch graczy wykonuje komendy jak prawdziwi gracze
#      (odliczanie, ruch, obrażenia, cooldown, Tab, GUI, uprawnienia, gracze offline).
#      Na serwerach 26.2 i 26.3 boty (klient 26.1) łączą się przez ViaVersion.
#
# Użycie: scripts/server-test.sh <paper|purpur> <wersja>
# Wymaga: java 25, node, curl, jq oraz zbudowanych build/libs/FineHomes.jar
#         i smoke-test/build/libs/FineHomesSmokeTest.jar.
set -euo pipefail

TYPE="${1:?Podaj typ serwera: paper albo purpur}"
VERSION="${2:?Podaj wersję, np. 26.3}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/test-server/$TYPE-$VERSION"
USER_AGENT="fine-homes-ci (https://github.com/devMateusz132/fine-homes)"
SUMMARY="${GITHUB_STEP_SUMMARY:-/dev/null}"

rm -rf "$WORK"
mkdir -p "$WORK/plugins"
cd "$WORK"

echo "::group::Pobieranie serwera $TYPE $VERSION"
if [ "$TYPE" = "paper" ]; then
  BUILD_JSON="$(curl -fsSL -H "User-Agent: $USER_AGENT" "https://fill.papermc.io/v3/projects/paper/versions/$VERSION/builds/latest")"
  SERVER_URL="$(jq -r '.downloads."server:default".url' <<<"$BUILD_JSON")"
  SERVER_BUILD="$(jq -r '.id' <<<"$BUILD_JSON")"
elif [ "$TYPE" = "purpur" ]; then
  SERVER_BUILD="$(curl -fsSL -H "User-Agent: $USER_AGENT" "https://api.purpurmc.org/v2/purpur/$VERSION" | jq -r '.builds.latest')"
  SERVER_URL="https://api.purpurmc.org/v2/purpur/$VERSION/$SERVER_BUILD/download"
else
  echo "Nieznany typ serwera: $TYPE" >&2
  exit 2
fi
curl -fsSL -H "User-Agent: $USER_AGENT" -o server.jar "$SERVER_URL"
echo "Serwer: $TYPE $VERSION build $SERVER_BUILD"
echo "::endgroup::"

cat > eula.txt <<'EOF'
eula=true
EOF
# Od 26.3 nowe serwery mają domyślnie włączoną białą listę - boty testowe nie byłyby wpuszczone.
cat > server.properties <<'EOF'
online-mode=false
white-list=false
enforce-whitelist=false
server-port=25599
view-distance=4
simulation-distance=4
spawn-protection=0
level-name=world
motd=FineHomes test
max-players=10
EOF
# Boty wysyłają komendy szybciej niż człowiek - na serwerze testowym wyłączamy limit spamu komend.
cat > spigot.yml <<'EOF'
commands:
  spam-exclusions:
  - /
  enable-spam-exclusions: true
EOF

cp "$ROOT/build/libs/FineHomes.jar" "$ROOT/smoke-test/build/libs/FineHomesSmokeTest.jar" plugins/

run_server() {
  local name="$1"
  shift
  if ! timeout 600 java -Xms1G -Xmx2G -Dfile.encoding=UTF-8 "$@" -jar server.jar --nogui < /dev/null > "server-$name.log" 2>&1; then
    echo "Serwer ($name) zakończył się błędem lub przekroczył czas" >&2
    tail -n 80 "server-$name.log" >&2
    return 1
  fi
}

check_result() {
  local file="$1"
  local label="$2"
  if [ ! -f "$file" ]; then
    echo "Brak pliku wyniku $file" >&2
    echo "- :x: $label: brak wyniku" >> "$SUMMARY"
    return 1
  fi
  cat "$file"
  local passed failed
  passed="$(grep -c '^PASS' "$file" || true)"
  failed="$(grep -c '^FAIL' "$file" || true)"
  if grep -q '^RESULT: SKIP' "$file"; then
    echo "- :warning: $label: pominięty - $(grep '^SKIP' "$file" | sed 's/^SKIP: //')" >> "$SUMMARY"
    echo "::warning title=$label pominięty ($TYPE $VERSION)::$(grep '^SKIP' "$file" | sed 's/^SKIP: //')"
    return 0
  fi
  if grep -q '^RESULT: PASS' "$file"; then
    echo "- :white_check_mark: $label: $passed sprawdzeń zaliczonych" >> "$SUMMARY"
    return 0
  fi
  echo "- :x: $label: $failed nieudanych sprawdzeń" >> "$SUMMARY"
  grep '^FAIL' "$file" | sed 's/^/  - /' >> "$SUMMARY"
  return 1
}

STATUS=0
echo "### $TYPE $VERSION (build $SERVER_BUILD)" >> "$SUMMARY"

echo "::group::Smoke test, faza 1"
run_server phase1 || STATUS=1
check_result plugins/FineHomesSmokeTest/result-1.txt "smoke test, faza 1" || STATUS=1
echo "::endgroup::"

echo "::group::Smoke test, faza 2 (restart)"
run_server phase2 || STATUS=1
check_result plugins/FineHomesSmokeTest/result-2.txt "trwałość danych po restarcie" || STATUS=1
echo "::endgroup::"

echo "::group::Test z botami"
rm -rf plugins/FineHomes plugins/FineHomesSmokeTest
if [[ "$VERSION" != 26.1* ]]; then
  # Klient botów to 26.1, a serwer jest nowszy: potrzebny ViaVersion i ViaBackwards (starsi klienci).
  for PROJECT in viaversion viabackwards; do
    VIA_URL="$(curl -fsSL -H "User-Agent: $USER_AGENT" \
      "https://api.modrinth.com/v2/project/$PROJECT/version?game_versions=%5B%22$VERSION%22%5D&loaders=%5B%22paper%22%5D" \
      | jq -r '.[0].files[0].url')"
    echo "$PROJECT: $VIA_URL"
    curl -fsSL -H "User-Agent: $USER_AGENT" -o "plugins/$PROJECT.jar" "$VIA_URL"
  done
fi
java -Xms1G -Xmx2G -Dfile.encoding=UTF-8 -Dfinehomes.e2e=true -jar server.jar --nogui < /dev/null > server-e2e.log 2>&1 &
SERVER_PID=$!
E2E_EXIT=0
node "$ROOT/e2e/run.js" 127.0.0.1 25599 "$WORK/plugins/FineHomesSmokeTest/e2e-ready" "$WORK/e2e-result.txt" || E2E_EXIT=$?
if [ "$E2E_EXIT" -eq 0 ]; then
  # Udany scenariusz kończy się komendą /fhtest stop - serwer zatrzymuje się sam.
  for _ in $(seq 1 120); do
    kill -0 "$SERVER_PID" 2>/dev/null || break
    sleep 1
  done
  if kill -0 "$SERVER_PID" 2>/dev/null; then
    echo "Serwer testu z botami nie zatrzymał się sam - zatrzymuję" >&2
    STATUS=1
  fi
elif [ "$E2E_EXIT" -ne 3 ]; then
  STATUS=1
fi
kill "$SERVER_PID" 2>/dev/null || true
wait "$SERVER_PID" 2>/dev/null || true
check_result e2e-result.txt "test z botami (prawdziwi gracze)" || STATUS=1
echo "::endgroup::"

echo "::group::Błędy FineHomes w logach serwera"
if grep -hE 'ERROR\]: \[FineHomes\]|SEVERE\]: \[FineHomes\]|at pl\.finehomes\.' server-*.log logs/*.log 2>/dev/null; then
  echo "W logach serwera są błędy FineHomes" >&2
  echo "- :x: błędy FineHomes w logach serwera" >> "$SUMMARY"
  STATUS=1
else
  echo "Brak błędów FineHomes w logach"
  echo "- :white_check_mark: brak błędów FineHomes w logach serwera" >> "$SUMMARY"
fi
echo "::endgroup::"

exit "$STATUS"
