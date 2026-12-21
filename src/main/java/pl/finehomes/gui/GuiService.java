package pl.finehomes.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import pl.finehomes.FineHomesPlugin;
import pl.finehomes.config.PluginSettings;
import pl.finehomes.home.HomeLimits;
import pl.finehomes.home.HomeResolver;
import pl.finehomes.message.MessageKey;
import pl.finehomes.message.MessageService;
import pl.finehomes.message.Placeholders;
import pl.finehomes.message.RecipientsFormat;
import pl.finehomes.model.Home;
import pl.finehomes.model.HomeNames;
import pl.finehomes.permission.Permissions;
import pl.finehomes.permission.PlayerLimits;
import pl.finehomes.util.Locations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Menu domów: lista domów własnych i udostępnionych (z paginacją), zarządzanie własnym domem,
 * zarządzanie udostępnieniami i potwierdzenie usunięcia. Menu buduje się przy otwarciu
 * z danych w pamięci, bez zapytań do bazy.
 */
public final class GuiService {

    private static final int PAGE_SIZE = 45;
    private static final int SLOT_PREVIOUS = 45;
    private static final int SLOT_INFO = 47;
    private static final int SLOT_CLOSE = 49;
    private static final int SLOT_NEXT = 53;

    private final FineHomesPlugin plugin;

    public GuiService(FineHomesPlugin plugin) {
        this.plugin = plugin;
    }

    /** Lista domów gracza: najpierw własne, potem udostępnione. */
    public void openHomes(Player player, int requestedPage) {
        UUID playerId = player.getUniqueId();
        PluginSettings settings = plugin.settings();
        MessageService messages = plugin.messages();
        List<Home> own = plugin.registry().ownedBy(playerId);
        List<Home> shared = settings.sharing().enabled() ? sortedShared(plugin.registry().sharedWith(playerId)) : List.of();
        List<Home> all = new ArrayList<>(own);
        all.addAll(shared);
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));

        Menu menu = new Menu(6, messages.render(MessageKey.GUI_TITLE_HOMES,
                Placeholders.text("page", page + 1), Placeholders.text("pages", pages)));
        int start = page * PAGE_SIZE;
        for (int slot = 0; slot < PAGE_SIZE && start + slot < all.size(); slot++) {
            Home home = all.get(start + slot);
            UUID homeId = home.id();
            if (home.isOwnedBy(playerId)) {
                menu.set(slot, ownItem(home, true), (clicker, click) -> {
                    if (click.isRightClick()) {
                        openManage(clicker, homeId);
                    } else {
                        teleport(clicker, homeId);
                    }
                });
            } else {
                menu.set(slot, sharedItem(home), (clicker, click) -> teleport(clicker, homeId));
            }
        }
        if (all.isEmpty()) {
            menu.set(22, item(Material.PAPER, messages.itemName(MessageKey.GUI_EMPTY_NAME),
                    messages.itemLines(MessageKey.GUI_EMPTY_LORE)), null);
        }
        if (page > 0) {
            menu.set(SLOT_PREVIOUS, item(Material.ARROW, messages.itemName(MessageKey.GUI_PREVIOUS), List.of()),
                    (clicker, click) -> openHomes(clicker, page - 1));
        }
        int limit = PlayerLimits.homeLimit(player, settings.limits().defaultLimit());
        Component limitText = limit == HomeLimits.UNLIMITED ? messages.render(MessageKey.HOMES_UNLIMITED) : Component.text(limit);
        menu.set(SLOT_INFO, item(Material.BOOK, messages.itemName(MessageKey.GUI_INFO_NAME),
                messages.itemLines(MessageKey.GUI_INFO_LORE, Placeholders.text("count", own.size()),
                        Placeholders.component("limit", limitText), Placeholders.text("shared", shared.size()))), null);
        menu.set(SLOT_CLOSE, item(Material.BARRIER, messages.itemName(MessageKey.GUI_CLOSE), List.of()),
                (clicker, click) -> clicker.closeInventory());
        if (page < pages - 1) {
            menu.set(SLOT_NEXT, item(Material.ARROW, messages.itemName(MessageKey.GUI_NEXT), List.of()),
                    (clicker, click) -> openHomes(clicker, page + 1));
        }
        menu.open(player);
    }

    /** Zarządzanie własnym domem. */
    public void openManage(Player player, UUID homeId) {
        Optional<Home> found = ownHome(player, homeId);
        if (found.isEmpty()) {
            openHomes(player, 0);
            return;
        }
        Home home = found.get();
        MessageService messages = plugin.messages();
        Menu menu = new Menu(3, messages.render(MessageKey.GUI_TITLE_MANAGE, Placeholders.text("home", home.name())));
        menu.set(4, ownItem(home, false), null);
        menu.set(10, item(Material.ENDER_PEARL, messages.itemName(MessageKey.GUI_MANAGE_TELEPORT), List.of()),
                (clicker, click) -> teleport(clicker, homeId));
        menu.set(11, item(Material.NAME_TAG, messages.itemName(MessageKey.GUI_MANAGE_RENAME), List.of()),
                (clicker, click) -> askInChat(clicker, homeId, ChatInputService.Kind.RENAME, Permissions.RENAME));
        Component currentDescription = home.hasDescription()
                ? Component.text(home.description())
                : messages.render(MessageKey.GUI_MANAGE_DESCRIPTION_NONE);
        menu.set(12, item(Material.OAK_SIGN, messages.itemName(MessageKey.GUI_MANAGE_DESCRIPTION),
                        messages.itemLines(MessageKey.GUI_MANAGE_DESCRIPTION_LORE,
                                Placeholders.component("description", currentDescription))),
                (clicker, click) -> askInChat(clicker, homeId, ChatInputService.Kind.DESCRIPTION, Permissions.DESCRIPTION));
        if (plugin.settings().sharing().enabled()) {
            menu.set(14, item(Material.PLAYER_HEAD, messages.itemName(MessageKey.GUI_MANAGE_SHARE), List.of()),
                    (clicker, click) -> askInChat(clicker, homeId, ChatInputService.Kind.SHARE, Permissions.SHARE));
        }
        menu.set(16, item(Material.WRITABLE_BOOK, messages.itemName(MessageKey.GUI_MANAGE_SHARES),
                        messages.itemLines(MessageKey.GUI_MANAGE_SHARES_LORE, Placeholders.text("count", home.sharedWith().size()))),
                (clicker, click) -> openShares(clicker, homeId, 0));
        menu.set(18, item(Material.ARROW, messages.itemName(MessageKey.GUI_BACK), List.of()),
                (clicker, click) -> openHomes(clicker, 0));
        menu.set(22, item(Material.TNT, messages.itemName(MessageKey.GUI_MANAGE_DELETE), List.of()),
                (clicker, click) -> openConfirmDelete(clicker, homeId));
        menu.open(player);
    }

    /** Lista osób z dostępem do domu - kliknięcie odbiera dostęp. */
    public void openShares(Player player, UUID homeId, int requestedPage) {
        Optional<Home> found = ownHome(player, homeId);
        if (found.isEmpty()) {
            openHomes(player, 0);
            return;
        }
        Home home = found.get();
        MessageService messages = plugin.messages();
        List<UUID> recipients = home.sharedWith().stream()
                .sorted(Comparator.comparing(uuid -> HomeNames.key(plugin.directory().displayName(uuid))))
                .toList();
        int pages = Math.max(1, (recipients.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        Menu menu = new Menu(6, messages.render(MessageKey.GUI_TITLE_SHARES, Placeholders.text("home", home.name()),
                Placeholders.text("page", page + 1), Placeholders.text("pages", pages)));
        int start = page * PAGE_SIZE;
        for (int slot = 0; slot < PAGE_SIZE && start + slot < recipients.size(); slot++) {
            UUID recipient = recipients.get(start + slot);
            String name = plugin.directory().displayName(recipient);
            menu.set(slot, head(recipient, messages.itemName(MessageKey.GUI_SHARE_ENTRY_NAME, Placeholders.text("player", name)),
                    messages.itemLines(MessageKey.GUI_SHARE_ENTRY_LORE)), (clicker, click) -> {
                if (!clicker.hasPermission(Permissions.UNSHARE)) {
                    messages.send(clicker, MessageKey.NO_PERMISSION);
                    return;
                }
                ownHome(clicker, homeId).ifPresent(latest -> plugin.actions().unshare(clicker, latest, recipient, () -> {
                    if (clicker.isOnline()) {
                        openShares(clicker, homeId, page);
                    }
                }));
            });
        }
        if (recipients.isEmpty()) {
            menu.set(22, item(Material.PAPER, messages.itemName(MessageKey.GUI_SHARES_EMPTY), List.of()), null);
        }
        if (page > 0) {
            menu.set(SLOT_PREVIOUS, item(Material.ARROW, messages.itemName(MessageKey.GUI_PREVIOUS), List.of()),
                    (clicker, click) -> openShares(clicker, homeId, page - 1));
        }
        menu.set(SLOT_CLOSE, item(Material.ARROW, messages.itemName(MessageKey.GUI_BACK), List.of()),
                (clicker, click) -> openManage(clicker, homeId));
        if (page < pages - 1) {
            menu.set(SLOT_NEXT, item(Material.ARROW, messages.itemName(MessageKey.GUI_NEXT), List.of()),
                    (clicker, click) -> openShares(clicker, homeId, page + 1));
        }
        menu.open(player);
    }

    /** Potwierdzenie usunięcia domu. */
    public void openConfirmDelete(Player player, UUID homeId) {
        Optional<Home> found = ownHome(player, homeId);
        if (found.isEmpty()) {
            openHomes(player, 0);
            return;
        }
        Home home = found.get();
        MessageService messages = plugin.messages();
        Menu menu = new Menu(3, messages.render(MessageKey.GUI_TITLE_CONFIRM, Placeholders.text("home", home.name())));
        menu.set(13, ownItem(home, false), null);
        menu.set(11, item(Material.RED_CONCRETE, messages.itemName(MessageKey.GUI_CONFIRM_YES), List.of()), (clicker, click) -> {
            clicker.closeInventory();
            if (!clicker.hasPermission(Permissions.DELHOME)) {
                messages.send(clicker, MessageKey.NO_PERMISSION);
                return;
            }
            ownHome(clicker, homeId).ifPresentOrElse(
                    latest -> plugin.actions().delete(clicker, latest, HomeResolver.Access.OWNER, () -> { }),
                    () -> messages.send(clicker, MessageKey.HOME_NOT_FOUND, Placeholders.text("home", home.name())));
        });
        menu.set(15, item(Material.GRAY_CONCRETE, messages.itemName(MessageKey.GUI_CONFIRM_NO), List.of()),
                (clicker, click) -> openManage(clicker, homeId));
        menu.open(player);
    }

    /** Zamyka menu wszystkim graczom (wyłączanie pluginu). */
    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
                player.closeInventory();
            }
        }
    }

    private void teleport(Player player, UUID homeId) {
        player.closeInventory();
        MessageService messages = plugin.messages();
        if (!player.hasPermission(Permissions.HOME)) {
            messages.send(player, MessageKey.NO_PERMISSION);
            return;
        }
        Optional<Home> home = plugin.registry().byId(homeId);
        if (home.isEmpty()) {
            messages.send(player, MessageKey.TELEPORT_HOME_GONE);
            return;
        }
        UUID playerId = player.getUniqueId();
        HomeResolver.Access access;
        if (home.get().isOwnedBy(playerId)) {
            access = HomeResolver.Access.OWNER;
        } else if (plugin.settings().sharing().enabled() && home.get().isSharedWith(playerId)) {
            access = HomeResolver.Access.SHARED;
        } else if (player.hasPermission(Permissions.ADMIN_TELEPORT)) {
            access = HomeResolver.Access.ADMIN;
        } else {
            messages.send(player, MessageKey.TELEPORT_NO_ACCESS);
            return;
        }
        plugin.teleportService().request(player, home.get(), access);
    }

    /** Zamyka menu i czeka, aż gracz wpisze na czacie nową nazwę domu, opis albo nick (bez komendy). */
    private void askInChat(Player player, UUID homeId, ChatInputService.Kind kind, String permission) {
        player.closeInventory();
        if (!player.hasPermission(permission)) {
            plugin.messages().send(player, MessageKey.NO_PERMISSION);
            return;
        }
        ownHome(player, homeId).ifPresent(home -> plugin.chatInput().start(player, home, kind));
    }

    private Optional<Home> ownHome(Player player, UUID homeId) {
        return plugin.registry().byId(homeId).filter(home -> home.isOwnedBy(player.getUniqueId()));
    }

    private ItemStack ownItem(Home home, boolean withActions) {
        PluginSettings.Gui gui = plugin.settings().gui();
        MessageService messages = plugin.messages();
        World world = Locations.resolveWorld(home.position());
        List<Component> lore = new ArrayList<>(messages.itemLines(MessageKey.GUI_OWN_LORE, positionPlaceholders(home, world,
                Placeholders.text("count", home.sharedWith().size()))));
        lore.addAll(descriptionLines(home));
        if (home.isShared() && gui.showRecipientNames()) {
            lore.addAll(messages.itemLines(MessageKey.GUI_OWN_RECIPIENTS, Placeholders.component("recipients",
                    RecipientsFormat.format(messages, plugin.directory(), home.sharedWith(), gui.maxRecipientNames()))));
        }
        if (world == null) {
            lore.addAll(messages.itemLines(MessageKey.GUI_UNAVAILABLE_LORE, Placeholders.text("world", home.position().worldName())));
        }
        if (withActions) {
            lore.addAll(messages.itemLines(MessageKey.GUI_OWN_ACTIONS));
        }
        Material material = world == null ? gui.unavailableHome() : gui.ownHome();
        return item(material, messages.itemName(MessageKey.GUI_OWN_NAME, Placeholders.text("home", home.name())), lore);
    }

    private ItemStack sharedItem(Home home) {
        PluginSettings.Gui gui = plugin.settings().gui();
        MessageService messages = plugin.messages();
        World world = Locations.resolveWorld(home.position());
        List<Component> lore = new ArrayList<>(messages.itemLines(MessageKey.GUI_SHARED_LORE, positionPlaceholders(home, world,
                Placeholders.text("owner", plugin.directory().displayName(home.owner())))));
        lore.addAll(descriptionLines(home));
        if (world == null) {
            lore.addAll(messages.itemLines(MessageKey.GUI_UNAVAILABLE_LORE, Placeholders.text("world", home.position().worldName())));
        }
        lore.addAll(messages.itemLines(MessageKey.GUI_SHARED_ACTIONS));
        Component tag = messages.parse(plugin.settings().sharing().sharedTag());
        Material material = world == null ? gui.unavailableHome() : gui.sharedHome();
        return item(material, messages.itemName(MessageKey.GUI_SHARED_NAME, Placeholders.text("home", home.name()),
                Placeholders.component("tag", tag)), lore);
    }

    /** Linie opisu domu (zwykły tekst), puste, gdy dom nie ma opisu. */
    private List<Component> descriptionLines(Home home) {
        if (!home.hasDescription()) {
            return List.of();
        }
        return plugin.messages().itemLines(MessageKey.GUI_DESCRIPTION_LORE, Placeholders.text("description", home.description()));
    }

    private static TagResolver positionPlaceholders(Home home, World world, TagResolver extra) {
        String worldName = world == null ? home.position().worldName() : world.getName();
        return TagResolver.resolver(
                Placeholders.text("world", worldName),
                Placeholders.text("x", home.position().blockX()),
                Placeholders.text("y", home.position().blockY()),
                Placeholders.text("z", home.position().blockZ()),
                extra);
    }

    private List<Home> sortedShared(List<Home> homes) {
        return homes.stream()
                .sorted(Comparator.comparing((Home home) -> HomeNames.key(plugin.directory().displayName(home.owner())))
                        .thenComparing(Home::key))
                .toList();
    }

    private static ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack stack = ItemStack.of(material);
        stack.editMeta(meta -> {
            meta.displayName(name);
            if (!lore.isEmpty()) {
                meta.lore(lore);
            }
        });
        return stack;
    }

    private static ItemStack head(UUID owner, Component name, List<Component> lore) {
        ItemStack stack = ItemStack.of(Material.PLAYER_HEAD);
        stack.editMeta(SkullMeta.class, meta -> {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(owner));
            meta.displayName(name);
            meta.lore(lore);
        });
        return stack;
    }
}
