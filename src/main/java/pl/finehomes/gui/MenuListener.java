package pl.finehomes.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.Plugin;

import java.util.logging.Level;

/** Blokuje przenoszenie przedmiotów w menu i przekazuje kliknięcia do akcji slotów. */
public final class MenuListener implements Listener {

    private final Plugin plugin;

    public MenuListener(Plugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof Menu menu)) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != top || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        Menu.ClickAction action = menu.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        // Otwieranie i zamykanie okien wewnątrz zdarzenia kliknięcia jest niezalecane - akcja w następnym ticku.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.getOpenInventory().getTopInventory() != top) {
                return;
            }
            try {
                action.run(player, event.getClick());
            } catch (RuntimeException error) {
                plugin.getLogger().log(Level.SEVERE, "Błąd akcji menu domów dla " + player.getName(), error);
                player.closeInventory();
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Menu) {
            event.setCancelled(true);
        }
    }
}
