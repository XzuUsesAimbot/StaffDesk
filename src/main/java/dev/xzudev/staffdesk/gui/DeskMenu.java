package dev.xzudev.staffdesk.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** A per-view slot map: neither titles nor item metadata confer authority. */
final class DeskMenu implements InventoryHolder {
    private final Inventory inventory;
    private final UUID owner;
    private final Map<Integer, Consumer<Player>> buttons = new HashMap<>();

    DeskMenu(Player viewer, Component title) {
        owner = viewer.getUniqueId();
        inventory = Bukkit.createInventory(this, 54, title);
    }

    @Override public Inventory getInventory() { return inventory; }

    void put(int slot, ItemStack icon, Consumer<Player> button) {
        inventory.setItem(slot, icon);
        if (button != null) buttons.put(slot, button);
    }

    static final class Guard implements Listener {
        private final Plugin plugin;
        private final Consumer<Player> deny;

        Guard(Plugin plugin, Consumer<Player> deny) { this.plugin = plugin; this.deny = deny; }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void click(InventoryClickEvent event) {
            if (!(event.getView().getTopInventory().getHolder() instanceof DeskMenu menu)) return;
            boolean blocked = event.isCancelled();
            event.setCancelled(true); // Includes the bottom inventory, hotbar swaps and collect-to-cursor.
            if (blocked || !(event.getWhoClicked() instanceof Player player)) return;
            boolean permitted = menu.owner.equals(player.getUniqueId()) && player.hasPermission("staffdesk.reports");
            var button = menu.buttons.get(event.getRawSlot());
            if (permitted && (event.getClick() != ClickType.LEFT || button == null)) return;
            // Bukkit disallows changing the open inventory inside a click transaction.
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline() || player.getOpenInventory().getTopInventory().getHolder() != menu) return;
                if (!permitted || !player.hasPermission("staffdesk.reports")) deny.accept(player);
                else button.accept(player);
            });
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void drag(InventoryDragEvent event) {
            if (event.getView().getTopInventory().getHolder() instanceof DeskMenu) event.setCancelled(true);
        }
    }
}
