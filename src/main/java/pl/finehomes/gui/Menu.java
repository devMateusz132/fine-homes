package pl.finehomes.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Menu oparte na skrzyni. Przedmiotów nie da się wyjąć ani włożyć - każde kliknięcie
 * jest anulowane, a akcja przypisana do slotu wykonuje się w następnym ticku.
 */
public final class Menu implements InventoryHolder {

    /** Akcja po kliknięciu slotu. */
    @FunctionalInterface
    public interface ClickAction {
        void run(Player player, ClickType click);
    }

    private final Inventory inventory;
    private final Map<Integer, ClickAction> actions = new HashMap<>();

    Menu(int rows, Component title) {
        this.inventory = Bukkit.createInventory(this, rows * 9, title);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    void set(int slot, ItemStack item, ClickAction action) {
        inventory.setItem(slot, item);
        if (action == null) {
            actions.remove(slot);
        } else {
            actions.put(slot, action);
        }
    }

    ClickAction action(int slot) {
        return actions.get(slot);
    }

    void open(Player player) {
        player.openInventory(inventory);
    }
}
