'use strict';
// Testy Fine Homes z prawdziwymi graczami: dwa boty (Alice i Bob) łączą się z serwerem testowym
// uruchomionym z -Dfinehomes.e2e=true i wykonują komendy tak, jak gracze.
// Użycie: node run.js [host] [port] [plik-gotowości] [plik-wyniku]
// (domyślnie wynik w e2e-result.txt, kod wyjścia 0 przy sukcesie)

const fs = require('fs');
const mineflayer = require('mineflayer');

const HOST = process.argv[2] || '127.0.0.1';
const PORT = Number(process.argv[3] || 25599);
const CLIENT_VERSION = process.env.E2E_CLIENT_VERSION || '26.1';
const READY_FILE = process.env.E2E_READY_FILE || process.argv[4];
const RESULT_FILE = process.env.E2E_RESULT || process.argv[5] || 'e2e-result.txt';

const P1 = 'world 64 180 64';
const P2 = 'world 96 180 96';
const P3 = 'world 128 180 128';
const NETHER = 'world_nether 64 100 64';
const END = 'world_the_end 200 80 200';

const results = [];
let failures = 0;

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function check(name, passed, detail) {
  const line = `${passed ? 'PASS' : 'FAIL'}: ${name}${!passed && detail ? ` (${detail})` : ''}`;
  if (!passed) failures++;
  results.push(line);
  console.log(line);
}

function join(username) {
  return new Promise((resolve, reject) => {
    const bot = mineflayer.createBot({ host: HOST, port: PORT, username, version: CLIENT_VERSION, auth: 'offline' });
    bot.log = [];
    bot.on('messagestr', (message) => {
      bot.log.push(message);
      console.log(`  [${username}] ${message}`);
    });
    bot.commandRoots = [];
    bot._client.on('declare_commands', (packet) => {
      try {
        const root = packet.nodes[packet.rootIndex];
        bot.commandRoots = root.children.map((index) => {
          const node = packet.nodes[index];
          return node && node.extraNodeData ? node.extraNodeData.name || node.extraNodeData : '';
        }).map(String);
      } catch (error) {
        console.log(`  [${username}] nie udało się odczytać drzewa komend: ${error.message}`);
      }
    });
    bot.on('kicked', (reason) => {
      bot.kickReason = JSON.stringify(reason);
      console.log(`  [${username}] WYRZUCONY: ${bot.kickReason}`);
    });
    bot.once('spawn', () => setTimeout(() => resolve(bot), 1500));
    bot.once('kicked', (reason) => reject(new Error(`${username} wyrzucony: ${JSON.stringify(reason)}`)));
    bot.once('error', reject);
  });
}

/** Czy komenda jest na liście wysłanej klientowi (to z niej klient buduje podpowiedzi nazw komend). */
function hasCommand(bot, name) {
  return bot.commandRoots.includes(name) || bot.commandRoots.includes(`finehomes:${name}`);
}

async function waitFor(bot, pattern, timeout = 8000, since = 0) {
  const end = Date.now() + timeout;
  while (Date.now() < end) {
    for (let index = since; index < bot.log.length; index++) {
      if (pattern.test(bot.log[index])) return true;
    }
    await sleep(50);
  }
  return false;
}

async function cmd(bot, command, pattern, timeout = 8000) {
  const mark = bot.log.length;
  bot.chat(command);
  return waitFor(bot, pattern, timeout, mark);
}

async function tp(bot, spot) {
  const ok = await cmd(bot, `/fhtest tp ${spot}`, /\[fhtest\] tp ok/);
  await sleep(1200);
  return ok;
}

async function perm(bot, node, value) {
  await cmd(bot, `/fhtest perm ${node} ${value}`, /\[fhtest\] perm ok/);
  await sleep(300);
}

async function tab(bot, text) {
  try {
    const matches = await bot.tabComplete(text, false, false, 5000);
    return (matches || []).map((match) => (typeof match === 'string' ? match : match.match));
  } catch (error) {
    return [];
  }
}

function waitWindow(bot, timeout = 5000) {
  return new Promise((resolve) => {
    const timer = setTimeout(() => resolve(null), timeout);
    bot.once('windowOpen', (window) => {
      clearTimeout(timer);
      resolve(window);
    });
  });
}

function titleOf(window) {
  if (!window) return '';
  const title = window.title;
  return typeof title === 'string' ? title : JSON.stringify(title);
}

function near(bot, x, y, z) {
  const position = bot.entity.position;
  return Math.abs(position.x - x) < 1.5 && Math.abs(position.y - y) < 1.5 && Math.abs(position.z - z) < 1.5;
}

function dimension(bot) {
  return String(bot.game.dimension || '');
}

async function walk(bot, ms) {
  bot.setControlState('forward', true);
  await sleep(ms);
  bot.setControlState('forward', false);
}

/** Teleportacja do domu z odliczaniem; zwraca true po komunikacie o sukcesie. */
async function goHome(bot, home) {
  const mark = bot.log.length;
  bot.chat(`/home ${home}`);
  const ok = await waitFor(bot, new RegExp(`Przeniesiono do domu ${home}`), 9000, mark);
  await sleep(1500);
  return ok;
}

async function scenario() {
  let alice = await join('Alice');
  let bob = await join('Bob');
  await sleep(3000);
  const kicked = alice.kickReason || bob.kickReason;
  if (kicked) throw new Error(`bot wyrzucony tuż po wejściu: ${kicked}`);
  check('boty dołączyły do serwera', true);
  await tp(alice, P1);
  await tp(bob, P2);

  // Tworzenie domów, walidacja, limity, aliasy
  check('/sethome tworzy dom', await cmd(alice, '/sethome baza', /Utworzono dom baza/));
  check('nazwy bez rozróżniania wielkości liter', await cmd(alice, '/sethome BAZA', /Masz już dom o nazwie BAZA/));
  check('walidacja nazwy (dwukropek)', await cmd(alice, '/sethome zły:dom', /niedozwolone znaki/));
  await tp(alice, P2);
  check('alias /sh', await cmd(alice, '/sh farma', /Utworzono dom farma/));
  await tp(alice, P3);
  check('trzeci dom (limit 3/3)', await cmd(alice, '/sethome trzeci', /Utworzono dom trzeci.*Domy: 3\/3/));
  check('domyślny limit 3', await cmd(alice, '/sethome czwarty', /Osiągnięto limit domów \(3\/3\)/));
  await perm(alice, 'finehomes.limit.5', 'true');
  check('limit z uprawnienia finehomes.limit.5', await cmd(alice, '/sethome czwarty', /Utworzono dom czwarty.*Domy: 4\/5/));
  check('alias /dh', await cmd(alice, '/dh czwarty', /Usunięto dom czwarty/));
  await perm(alice, 'finehomes.limit.5', 'unset');

  // Lista domów
  check('/homes: nagłówek z limitem', await cmd(alice, '/homes', /Twoje domy \(3\/3\)/));
  check('/homes: dom nieudostępniony bez oznaczeń', await waitFor(alice, /• farma \(world\)$/, 3000));

  // Udostępnianie
  const bobMark = bob.log.length;
  check('/sharehome', await cmd(alice, '/sharehome baza Bob', /Udostępniono dom baza graczowi Bob/));
  check('powiadomienie odbiorcy online', await waitFor(bob, /Alice udostępnił Ci dom baza/, 5000, bobMark));
  check('właściciel widzi, komu udostępnił', await cmd(alice, '/homes', /baza \(world\) - Udostępniono: Bob/));
  check('brak podwójnego udostępnienia', await cmd(alice, '/sharehome baza Bob', /jest już udostępniony graczowi Bob/));
  check('odbiorca widzi [shared] i właściciela', await cmd(bob, '/homes', /baza \[shared\] \(world\) - Właściciel: Alice/));

  // Podpowiedzi Tab
  const aliceHomes = await tab(alice, '/home ');
  check('Tab /home: własne domy', ['baza', 'farma', 'trzeci'].every((name) => aliceHomes.includes(name)), aliceHomes.join(','));
  const bobHomes = await tab(bob, '/home ');
  check('Tab /home: dom udostępniony bez [shared]', bobHomes.includes('baza'), bobHomes.join(','));
  const recipients = await tab(alice, '/unsharehome baza ');
  check('Tab /unsharehome: odbiorcy domu', recipients.includes('Bob'), recipients.join(','));
  const bobDelete = await tab(bob, '/delhome ');
  check('Tab /delhome: tylko własne domy', !bobDelete.includes('baza'), bobDelete.join(','));
  check('lista komend gracza zawiera komendy domów', hasCommand(bob, 'home') && hasCommand(bob, 'sethome') && hasCommand(bob, 'h'),
    bob.commandRoots.filter((name) => name.includes('home')).join(','));
  check('komenda administracyjna ukryta bez uprawnień', !hasCommand(bob, 'finehomes'));

  // Teleportacja do domu udostępnionego, cooldown
  check('odliczanie 3 s', await cmd(bob, '/home baza', /Teleportacja do baza za 3 s/));
  check('teleportacja do domu udostępnionego', await waitFor(bob, /Przeniesiono do domu baza gracza Alice/, 6000));
  await sleep(1000);
  check('pozycja po teleportacji', near(bob, 64.5, 180, 64.5), JSON.stringify(bob.entity.position));
  check('cooldown po teleportacji (alias /h)', await cmd(bob, '/h baza', /Następna teleportacja będzie możliwa za/));

  // Anulowanie ruchem, brak cooldownu po anulowaniu, obrót kamerą
  check('start odliczania', await cmd(alice, '/h baza', /Teleportacja do baza za 3 s/));
  await walk(alice, 800);
  check('ruch anuluje teleportację', await waitFor(alice, /anulowana, bo się poruszyłeś/, 4000));
  check('brak cooldownu po anulowaniu', await cmd(alice, '/h baza', /Teleportacja do baza za 3 s/));
  await alice.look(Math.PI, 0.6, true);
  await sleep(400);
  await alice.look(0, -0.6, true);
  check('obrót kamerą nie anuluje', await waitFor(alice, /Przeniesiono do domu baza\./, 6000));
  await sleep(1000);

  // Jedna teleportacja naraz, obrażenia
  await perm(alice, 'finehomes.cooldown.bypass', 'true');
  check('omijanie cooldownu uprawnieniem', await cmd(alice, '/h farma', /Teleportacja do farma za 3 s/));
  check('nie można uruchomić dwóch teleportacji', await cmd(alice, '/h trzeci', /Trwa już odliczanie/));
  alice.chat('/fhtest damage');
  check('obrażenia anulują teleportację', await waitFor(alice, /otrzymałeś obrażenia/, 3000));

  // Teleportacja między wymiarami
  check('usunięcie domu', await cmd(alice, '/delhome trzeci', /Usunięto dom trzeci/));
  await perm(alice, 'finehomes.limit.5', 'true');
  await tp(alice, NETHER);
  check('gracz w Netherze', dimension(alice).includes('nether'), dimension(alice));
  check('dom w Netherze', await cmd(alice, '/sethome piekło', /Utworzono dom piekło w świecie world_nether/));
  await tp(alice, END);
  check('dom w Endzie', await cmd(alice, '/sethome kraniec', /Utworzono dom kraniec w świecie world_the_end/));
  check('End -> Overworld', (await goHome(alice, 'baza')) && dimension(alice).includes('overworld'), dimension(alice));
  check('Overworld -> Nether', (await goHome(alice, 'piekło')) && dimension(alice).includes('nether'), dimension(alice));
  check('Nether -> End', (await goHome(alice, 'kraniec')) && dimension(alice).includes('end'), dimension(alice));
  check('End -> Overworld (powrót)', (await goHome(alice, 'baza')) && near(alice, 64.5, 180, 64.5));

  // Zmiana nazwy, odbieranie dostępu, usuwanie udostępnień
  check('alias /rh', await cmd(alice, '/rh farma ferma', /Zmieniono nazwę domu farma na ferma/));
  const bobMark2 = bob.log.length;
  check('/unsharehome', await cmd(alice, '/unsharehome baza Bob', /Odebrano graczowi Bob dostęp do domu baza/));
  check('powiadomienie o odebraniu dostępu', await waitFor(bob, /Alice odebrał Ci dostęp do domu baza/, 5000, bobMark2));
  await perm(bob, 'finehomes.cooldown.bypass', 'true');
  check('odbiorca natychmiast traci dostęp', await cmd(bob, '/home baza', /Nie znaleziono domu baza/));
  await cmd(alice, '/sharehome ferma Bob', /Udostępniono dom ferma/);
  check('usunięcie domu usuwa udostępnienia', await cmd(alice, '/dh ferma', /Dostęp stracili też gracze, którym był udostępniony: 1/));
  check('dom znika z listy odbiorcy', await cmd(bob, '/homes', /Nie masz jeszcze żadnego domu/));

  // Uprawnienia
  check('/homes <gracz> bez uprawnienia', await cmd(bob, '/homes Alice', /Nie masz uprawnień/));
  await perm(bob, 'finehomes.homes.others', 'true');
  check('/homes <gracz> z uprawnieniem', await cmd(bob, '/homes Alice', /Domy gracza Alice/));
  await perm(bob, 'finehomes.sethome', 'false');
  check('brak uprawnienia do /sethome', await cmd(bob, '/sethome x', /Nie masz uprawnień/));
  await sleep(500);
  check('komenda bez uprawnienia znika z listy komend', !hasCommand(bob, 'sethome') && !hasCommand(bob, 'sh'));
  await perm(bob, 'finehomes.sethome', 'unset');
  await sleep(500);
  check('komenda wraca po przywróceniu uprawnienia', hasCommand(bob, 'sethome'));

  // GUI
  await tp(alice, P3);
  let windowPromise = waitWindow(alice);
  alice.chat('/homegui');
  let window = await windowPromise;
  check('GUI: menu domów się otwiera', titleOf(window).includes('Domy'), titleOf(window));
  check('GUI: własny dom jako czerwone łóżko', window && window.slots[0] && window.slots[0].name === 'red_bed',
    window && window.slots[0] ? window.slots[0].name : 'brak');
  check('GUI: przedmiot z informacją', window && window.slots[47] && window.slots[47].name === 'book');
  windowPromise = waitWindow(alice);
  if (window) await alice.clickWindow(0, 1, 0);
  const manage = await windowPromise;
  check('GUI: prawy klik otwiera zarządzanie domem', titleOf(manage).includes('Dom: baza'), titleOf(manage));
  if (manage) alice.closeWindow(manage);
  await sleep(500);
  windowPromise = waitWindow(alice);
  alice.chat('/homegui');
  window = await windowPromise;
  const guiMark = alice.log.length;
  if (window) await alice.clickWindow(0, 0, 0);
  check('GUI: kliknięcie domu teleportuje', await waitFor(alice, /Przeniesiono do domu baza/, 8000, guiMark));

  // Udostępnianie graczowi offline i lista po powrocie
  bob.quit();
  await sleep(2000);
  check('udostępnienie graczowi offline', await cmd(alice, '/sharehome kraniec Bob', /Udostępniono dom kraniec graczowi Bob/));
  bob = await join('Bob');
  check('dom widoczny po powrocie odbiorcy', await cmd(bob, '/homes', /kraniec \[shared\] \(world_the_end\) - Właściciel: Alice/));

  alice.chat('/fhtest stop');
  await sleep(500);
  bob.quit();
  alice.quit();
}

let watchdog;

(async () => {
  watchdog = setTimeout(() => {
    check('test zakończony w czasie', false, 'przekroczono 5 minut');
    finish(1);
  }, 5 * 60 * 1000);
  try {
    const readyFile = READY_FILE;
    if (readyFile) {
      const deadline = Date.now() + 180 * 1000;
      while (!fs.existsSync(readyFile) && Date.now() < deadline) await sleep(500);
      if (!fs.existsSync(readyFile)) throw new Error(`serwer nie zgłosił gotowości (${readyFile})`);
    }
    await scenario();
  } catch (error) {
    const reason = error && error.message ? error.message : String(error);
    // Warstwa tłumacząca protokół (ViaBackwards) odrzuca ruch klienta 26.1 jeszcze przed
    // jakimkolwiek pluginem. To ograniczenie narzędzia testowego, a nie Fine Homes: test jest
    // pomijany z opisem przyczyny i uruchomi się sam, gdy tłumaczenie zacznie działać.
    if (results.length === 0 && reason.includes('invalid_player_movement')) {
      clearTimeout(watchdog);
      results.push('SKIP: klient testowy 26.1 jest odrzucany przez warstwę tłumaczącą protokół '
        + '(ViaBackwards) przy pierwszym ruchu, zanim zadziała jakikolwiek plugin');
      skip(reason);
      return;
    }
    check('przebieg scenariusza', false, reason);
  }
  clearTimeout(watchdog);
  finish(failures === 0 ? 0 : 1);
})();

function skip(reason) {
  results.push(`RESULT: SKIP (${reason})`);
  fs.writeFileSync(RESULT_FILE, results.join('\n') + '\n', 'utf8');
  console.log(results.join('\n'));
  process.exit(3);
}

function finish(code) {
  results.push(`RESULT: ${failures === 0 ? 'PASS' : 'FAIL'} (błędów: ${failures})`);
  fs.writeFileSync(RESULT_FILE, results.join('\n') + '\n', 'utf8');
  console.log(results[results.length - 1]);
  process.exit(code);
}
