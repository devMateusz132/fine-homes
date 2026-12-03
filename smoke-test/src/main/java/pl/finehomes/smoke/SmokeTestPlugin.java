package pl.finehomes.smoke;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.ArmorStand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.home.HomeLimits;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.home.OperationResult;
import pl.finehomes.home.OperationStatus;
import pl.finehomes.model.Home;
import pl.finehomes.model.HomePosition;
import pl.finehomes.model.KnownPlayer;
import pl.finehomes.storage.StoredData;
import pl.finehomes.util.Locations;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.stream.Collectors;

/**
 * Test zgodności Fine Homes na prawdziwym serwerze Paper/Purpur.
 *
 * <p>Faza 1 sprawdza rejestrację komend i uprawnień, konfigurację, operacje na domach i udostępnieniach,
 * wyszukiwanie bezpiecznego miejsca, teleportację między Overworld, Netherem i Endem, obsługę
 * nieistniejącego świata oraz kopie zapasowe, po czym zapisuje stan i wyłącza serwer.
 * Faza 2 (po ponownym uruchomieniu) sprawdza, czy dane przetrwały restart.
 * Wynik trafia do plugins/FineHomesSmokeTest/result-&lt;faza&gt;.txt.</p>
 */
public final class SmokeTestPlugin extends JavaPlugin implements Listener {

    private static final List<String> LABELS = List.of("sethome", "sh", "delhome", "dh", "home", "h", "renhome", "rh",
            "homes", "sharehome", "unsharehome", "finehomes", "homegui", "hgui");
    private static final List<String> PERMISSIONS = List.of("finehomes.sethome", "finehomes.delhome", "finehomes.home",
            "finehomes.rename", "finehomes.homes", "finehomes.homes.others", "finehomes.share", "finehomes.unshare",
            "finehomes.limit.5", "finehomes.limit.10", "finehomes.limit.25", "finehomes.limit.unlimited",
            "finehomes.limit.bypass", "finehomes.teleport.bypass", "finehomes.cooldown.bypass", "finehomes.admin.reload",
            "finehomes.admin.delete", "finehomes.admin.viewshares", "finehomes.admin.teleport", "finehomes.gui");

    private final List<String> lines = new ArrayList<>();
    private final AtomicInteger severe = new AtomicInteger();
    private int failures;
    private boolean started;
    private FineHomesPlugin homes;

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void onServerLoad(ServerLoadEvent event) {
        if (started) {
            return;
        }
        started = true;
        if (Boolean.getBoolean("finehomes.e2e")) {
            E2eSupport e2e = new E2eSupport(this);
            java.util.Objects.requireNonNull(getCommand("fhtest")).setExecutor(e2e);
            e2e.start();
            return;
        }
        homes = (FineHomesPlugin) getServer().getPluginManager().getPlugin("FineHomes");
        if (homes != null) {
            homes.getLogger().addHandler(new Handler() {
                @Override
                public void publish(LogRecord record) {
                    if (record.getLevel().intValue() >= Level.SEVERE.intValue()) {
                        severe.incrementAndGet();
                    }
                }

                @Override
                public void flush() {
                }

                @Override
                public void close() {
                }
            });
        }
        Thread thread = new Thread(this::runAll, "FineHomes-SmokeTest");
        thread.setDaemon(true);
        thread.start();
    }

    private void runAll() {
        String phase = "1";
        try {
            Files.createDirectories(getDataPath());
            Path state = getDataPath().resolve("phase2.properties");
            check("serwer: " + Bukkit.getName() + " " + Bukkit.getVersion(), true);
            check("plugin FineHomes jest włączony", homes != null && homes.isEnabled());
            if (homes != null && homes.isEnabled()) {
                if (Files.exists(state)) {
                    phase = "2";
                    phaseTwo(state);
                } else {
                    phaseOne(state);
                }
            }
            check("brak błędów SEVERE w logach FineHomes", severe.get() == 0);
        } catch (Throwable error) {
            fail("nieoczekiwany wyjątek: " + error);
            getLogger().log(Level.SEVERE, "Błąd testu", error);
        } finally {
            writeResult(phase);
            Bukkit.getScheduler().runTask(this, Bukkit::shutdown);
        }
    }

    private void phaseOne(Path state) throws Exception {
        World overworld = sync(() -> Bukkit.getWorlds().getFirst());
        World nether = sync(() -> world(World.Environment.NETHER));
        World end = sync(() -> world(World.Environment.THE_END));
        check("istnieją światy Overworld, Nether i End", overworld != null && nether != null && end != null);

        for (String label : LABELS) {
            check("komenda /" + label + " należy do FineHomes", sync(() -> {
                Command command = Bukkit.getCommandMap().getCommand(label);
                return command instanceof PluginCommand pluginCommand && pluginCommand.getPlugin() == homes;
            }));
        }
        for (String node : PERMISSIONS) {
            check("uprawnienie " + node + " jest zarejestrowane",
                    sync(() -> Bukkit.getPluginManager().getPermission(node) != null));
        }
        for (String file : List.of("config.yml", "messages.yml", "homes.db")) {
            check("plik " + file + " istnieje", Files.exists(homes.getDataPath().resolve(file)));
        }

        PluginSettings defaults = homes.settings();
        check("domyślny limit 3, odliczanie 3 s, cooldown 10 s", defaults.limits().defaultLimit() == 3
                && defaults.teleport().warmupSeconds() == 3 && defaults.teleport().cooldownSeconds() == 10);
        check("/finehomes reload z konsoli", sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "finehomes reload"))
                && homes.settings() != defaults);

        Location overSpot = sync(() -> platform(overworld, 64, 180, 64));
        Location netherSpot = sync(() -> platform(nether, 64, 100, 64));
        Location endSpot = sync(() -> platform(end, 200, 80, 200));

        UUID alpha = UUID.randomUUID();
        UUID bravo = UUID.randomUUID();
        UUID charlie = UUID.randomUUID();
        UUID delta = UUID.randomUUID();
        sync(() -> {
            remember(alpha, "SmokeAlpha");
            remember(bravo, "SmokeBravo");
            remember(charlie, "SmokeCharlie");
            return null;
        });

        Home base = expectSuccess("utworzenie domu Baza (Overworld)", create(alpha, "Baza", overSpot, 3));
        Home hell = expectSuccess("utworzenie domu Piekło (Nether)", create(alpha, "Piekło", netherSpot, 3));
        Home edge = expectSuccess("utworzenie domu Kraniec (End)", create(alpha, "Kraniec", endSpot, 3));
        check("limit domów (4. dom przy limicie 3)", create(alpha, "Czwarty", overSpot, 3).status() == OperationStatus.LIMIT_REACHED);
        check("nazwa bez rozróżniania wielkości liter", create(alpha, "BAZA", overSpot, HomeLimits.UNLIMITED).status() == OperationStatus.NAME_TAKEN);
        check("odrzucenie nazwy ze znakiem :", create(alpha, "zły:znak", overSpot, HomeLimits.UNLIMITED).status() == OperationStatus.NAME_INVALID);

        expectSuccess("udostępnienie Baza graczowi SmokeBravo", await(sync(() -> homes.shareService().share(base, bravo))));
        expectSuccess("udostępnienie Baza graczowi SmokeCharlie", await(sync(() -> homes.shareService().share(base, charlie))));
        check("brak podwójnego udostępnienia", await(sync(() -> homes.shareService().share(base, bravo))).status() == OperationStatus.ALREADY_SHARED);
        check("brak udostępnienia samemu sobie", await(sync(() -> homes.shareService().share(base, alpha))).status() == OperationStatus.SHARE_SELF);
        check("dom udostępniony widoczny u odbiorcy", sync(() -> homes.registry().sharedWith(bravo).stream().anyMatch(h -> h.id().equals(base.id()))));

        check("odbiorca znajduje dom po samej nazwie", sync(() -> resolve(bravo, "baza")) instanceof HomeResolver.Found found
                && found.access() == HomeResolver.Access.SHARED);
        check("zapis właściciel:nazwa", sync(() -> resolve(charlie, "SmokeAlpha:Baza")) instanceof HomeResolver.Found);
        check("brak dostępu bez udostępnienia", sync(() -> resolve(delta, "SmokeAlpha:Baza")) instanceof HomeResolver.NotFound);
        check("odbiorca nie zarządza cudzym domem",
                sync(() -> homes.resolver().forManagement(bravo, "baza", false)) instanceof HomeResolver.NotOwner);

        Home beforeRename = latest(base);
        Home renamed = expectSuccess("zmiana nazwy Baza na Dom", await(sync(() -> homes.homeService().rename(beforeRename, "Dom"))));
        check("zmiana nazwy zachowuje udostępnienia i lokalizację", renamed != null
                && renamed.sharedWith().equals(Set.of(bravo, charlie)) && renamed.position().equals(base.position()));
        check("odbiorca widzi nową nazwę", sync(() -> homes.registry().sharedWith(bravo).stream().anyMatch(h -> h.name().equals("Dom"))));

        Home beforeUnshare = latest(base);
        expectSuccess("odebranie dostępu SmokeCharlie", await(sync(() -> homes.shareService().unshare(beforeUnshare, charlie))));
        check("po odebraniu dostępu brak teleportacji", sync(() -> resolve(charlie, "SmokeAlpha:Dom")) instanceof HomeResolver.NotFound);

        sync(() -> {
            remember(bravo, "SmokeBravo2");
            return null;
        });
        check("zmiana nicku odbiorcy aktualizuje listę", sync(() -> homes.directory().displayName(bravo).equals("SmokeBravo2")
                && homes.directory().findByName("SmokeBravo").isEmpty()));

        PluginSettings.Safety safety = homes.settings().safety();
        Location safe = await(sync(() -> homes.safeLocations().find(overSpot, safety)));
        check("bezpieczne miejsce zostaje bez zmian", safe != null && safe.distanceSquared(overSpot) < 0.0001);
        sync(() -> {
            overSpot.getBlock().setType(Material.LAVA, false);
            return null;
        });
        Location aroundLava = await(sync(() -> homes.safeLocations().find(overSpot, safety)));
        check("lawa: znaleziono inne, bezpieczne miejsce", aroundLava != null && !aroundLava.getBlock().equals(overSpot.getBlock())
                && sync(() -> aroundLava.getBlock().getType() != Material.LAVA));
        sync(() -> {
            overSpot.getBlock().setType(Material.STONE, false);
            overSpot.clone().add(0, 1, 0).getBlock().setType(Material.STONE, false);
            return null;
        });
        Location aroundStone = await(sync(() -> homes.safeLocations().find(overSpot, safety)));
        check("wnętrze bloków: znaleziono wolne miejsce", aroundStone != null && !aroundStone.getBlock().equals(overSpot.getBlock()));
        sync(() -> {
            overSpot.getBlock().setType(Material.AIR, false);
            overSpot.clone().add(0, 1, 0).getBlock().setType(Material.AIR, false);
            return null;
        });
        Location voidSpot = new Location(end, 300.5, 60, 300.5);
        check("pustka w Endzie: brak bezpiecznego miejsca", await(sync(() -> homes.safeLocations().find(voidSpot, safety))) == null);

        ArmorStand stand = sync(() -> overworld.spawn(overSpot, ArmorStand.class, entity -> entity.setGravity(false)));
        UUID standId = stand.getUniqueId();
        for (Home home : List.of(hell, edge, latest(base))) {
            Location destination = sync(() -> Locations.toLocation(Locations.resolveWorld(home.position()), home.position()));
            Location target = await(sync(() -> homes.safeLocations().find(destination, safety)));
            // Po zmianie wymiaru serwer może utworzyć nowy obiekt encji - zawsze pobieramy aktualny po UUID.
            org.bukkit.entity.Entity current = sync(() -> Bukkit.getEntity(standId));
            boolean moved = target != null && current != null && await(sync(() -> current.teleportAsync(target)));
            String where = sync(() -> {
                org.bukkit.entity.Entity after = Bukkit.getEntity(standId);
                return after == null ? "brak encji" : after.getWorld().getName();
            });
            check("teleportacja do " + home.name() + " (" + destination.getWorld().getEnvironment() + "), cel="
                            + (target == null ? "brak" : "ok") + ", wynik=" + moved + ", świat=" + where,
                    moved && where.equals(destination.getWorld().getName()));
        }
        sync(() -> {
            org.bukkit.entity.Entity current = Bukkit.getEntity(standId);
            if (current != null) {
                current.remove();
            }
            return null;
        });

        HomePosition missingWorld = new HomePosition(UUID.randomUUID(), "swiat_ktorego_nie_ma", 0, 64, 0, 0, 0);
        Home lost = expectSuccess("dom w nieistniejącym świecie", await(sync(() ->
                homes.homeService().create(delta, "Zaginiony", missingWorld, 3))));
        check("nieistniejący świat jest wykrywany", lost != null && sync(() -> Locations.resolveWorld(lost.position()) == null));
        check("lista domów z nieistniejącym światem (konsola)",
                sync(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "homes SmokeAlpha")));

        Home beforeDelete = latest(base);
        OperationResult<Home> deleted = await(sync(() -> homes.homeService().delete(beforeDelete)));
        check("usunięcie domu usuwa udostępnienia", deleted.isSuccess() && deleted.count() == 1
                && sync(() -> homes.registry().sharedWith(bravo).isEmpty()));
        StoredData stored = await(homes.storage().loadAll());
        check("baza nie zawiera udostępnień usuniętego domu", stored.homes().stream().noneMatch(h -> h.id().equals(base.id())));

        Home lasting = expectSuccess("utworzenie domu Trwały", create(alpha, "Trwały", overSpot, 3));
        if (lasting != null) {
            expectSuccess("udostępnienie Trwały graczowi SmokeBravo2", await(sync(() -> homes.shareService().share(lasting, bravo))));
        }

        Path backup = await(homes.backups().backupNow(true));
        check("kopia zapasowa bazy", Files.size(backup) > 0);

        Properties properties = new Properties();
        properties.setProperty("alpha", alpha.toString());
        properties.setProperty("bravo", bravo.toString());
        try (Writer writer = Files.newBufferedWriter(state, StandardCharsets.UTF_8)) {
            properties.store(writer, "Stan po fazie 1");
        }
    }

    private void phaseTwo(Path state) throws Exception {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(state, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        UUID alpha = UUID.fromString(properties.getProperty("alpha"));
        UUID bravo = UUID.fromString(properties.getProperty("bravo"));
        List<Home> own = sync(() -> homes.registry().ownedBy(alpha));
        Set<String> names = own.stream().map(Home::name).collect(Collectors.toSet());
        check("domy przetrwały restart: " + names, names.equals(Set.of("Piekło", "Kraniec", "Trwały")));
        check("udostępnienie przetrwało restart", own.stream().anyMatch(h -> h.name().equals("Trwały") && h.isSharedWith(bravo)));
        check("nicki przetrwały restart", sync(() -> homes.directory().displayName(alpha).equals("SmokeAlpha")
                && homes.directory().displayName(bravo).equals("SmokeBravo2")));
        for (Home home : own) {
            check("świat domu " + home.name() + " jest dostępny po restarcie",
                    sync(() -> Locations.resolveWorld(home.position()) != null));
        }
        check("udostępniony dom widoczny u odbiorcy po restarcie",
                sync(() -> homes.registry().sharedWith(bravo).stream().anyMatch(h -> h.name().equals("Trwały"))));
    }

    private World world(World.Environment environment) {
        return Bukkit.getWorlds().stream().filter(world -> world.getEnvironment() == environment).findFirst().orElse(null);
    }

    /**
     * Zamknięta komora 5 x 5 x 4 z podłogą z kamienia (bez fizyki, by nic do niej nie wpłynęło).
     * Chunk jest trzymany w pamięci biletem pluginu, bo bez graczy serwer od razu by go wyładował.
     */
    private Location platform(World world, int x, int y, int z) {
        world.getChunkAt(x >> 4, z >> 4);
        world.addPluginChunkTicket(x >> 4, z >> 4, this);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                world.getBlockAt(x + dx, y - 1, z + dz).setType(Material.STONE, false);
                world.getBlockAt(x + dx, y + 4, z + dz).setType(Material.STONE, false);
                for (int dy = 0; dy <= 3; dy++) {
                    world.getBlockAt(x + dx, y + dy, z + dz).setType(wall ? Material.STONE : Material.AIR, false);
                }
            }
        }
        return new Location(world, x + 0.5, y, z + 0.5);
    }

    private void remember(UUID uuid, String name) {
        homes.directory().observe(uuid, name);
        homes.storage().upsertPlayer(new KnownPlayer(uuid, name, System.currentTimeMillis()));
    }

    private HomeResolver.Resolution resolve(UUID viewer, String input) {
        return homes.resolver().forTeleport(viewer, input, false, true);
    }

    private Home latest(Home home) throws Exception {
        return sync(() -> homes.registry().byId(home.id()).orElse(home));
    }

    private OperationResult<Home> create(UUID owner, String name, Location location, int limit) throws Exception {
        return await(sync(() -> homes.homeService().create(owner, name, Locations.toPosition(location), limit)));
    }

    private Home expectSuccess(String name, OperationResult<Home> result) {
        check(name + " (" + result.status() + ")", result.isSuccess());
        return result.value();
    }

    private <T> T sync(Callable<T> task) throws Exception {
        return Bukkit.getScheduler().callSyncMethod(this, task).get(60, TimeUnit.SECONDS);
    }

    private static <T> T await(CompletableFuture<T> future) throws Exception {
        return future.get(60, TimeUnit.SECONDS);
    }

    private void check(String name, boolean passed) {
        if (passed) {
            lines.add("PASS: " + name);
            getLogger().info("[SMOKE] PASS: " + name);
        } else {
            fail(name);
        }
    }

    private void fail(String name) {
        failures++;
        lines.add("FAIL: " + name);
        getLogger().severe("[SMOKE] FAIL: " + name);
    }

    private void writeResult(String phase) {
        lines.add("RESULT: " + (failures == 0 ? "PASS" : "FAIL") + " (faza " + phase + ", błędów: " + failures + ")");
        try {
            Files.createDirectories(getDataPath());
            Files.write(getDataPath().resolve("result-" + phase + ".txt"), lines, StandardCharsets.UTF_8);
        } catch (IOException error) {
            getLogger().log(Level.SEVERE, "Nie można zapisać wyniku testu", error);
        }
    }
}
