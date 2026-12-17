package dev.xzudev.staffdesk.gui;

import dev.xzudev.staffdesk.command.ProfileCommand;
import dev.xzudev.staffdesk.config.SettingsService;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Chat handlers only claim prompts and suppress delivery; lookup and feedback run on the server thread. */
final class ProfileSearch implements Listener {
    static final class Prompt {
        private boolean claimed;
        private BukkitTask timeout;

        synchronized boolean consume(Runnable suppressDelivery) {
            if (claimed) return false;
            claimed = true;
            suppressDelivery.run();
            return true;
        }
    }
    private final ConcurrentHashMap<UUID, Prompt> prompts = new ConcurrentHashMap<>();
    private final Plugin plugin;
    private final SettingsService settings;

    ProfileSearch(Plugin plugin, SettingsService settings) {
        this.plugin = plugin;
        this.settings = settings;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    void begin(Player staff) {
        staff.closeInventory();
        if (!allowed(staff)) return;
        UUID id = staff.getUniqueId();
        clear(id);
        Prompt prompt = new Prompt();
        int seconds = settings.current().searchTimeoutSeconds();
        prompt.timeout = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            synchronized (prompt) {
                if (!prompt.claimed && prompts.remove(id, prompt)) staff.sendMessage("Player search timed out. Normal chat has resumed.");
            }
        }, seconds * 20L);
        prompts.put(id, prompt);
        staff.sendMessage("Private player search: enter a name or full UUID, or type 'cancel' within " + seconds + " seconds.");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void chat(AsyncChatEvent event) {
        Player staff = event.getPlayer();
        UUID id = staff.getUniqueId();
        Prompt prompt = prompts.get(id);
        if (prompt == null) return;
        synchronized (prompt) {
            if (prompts.get(id) != prompt || !prompt.consume(() -> {
                event.setCancelled(true);
                event.viewers().clear();
            })) return;
        }
        String input = PlainTextComponentSerializer.plainText().serialize(event.originalMessage()).strip();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!prompts.remove(id, prompt)) return;
            prompt.timeout.cancel();
            if (!staff.isOnline() || !allowed(staff)) return;
            if (input.equalsIgnoreCase("cancel")) staff.sendMessage("Player search cancelled.");
            else if (!ProfileCommand.validQuery(input)) staff.sendMessage("Invalid search. Use a player name or full UUID. Normal chat has resumed.");
            else staff.performCommand("staffdesk:staffprofile " + input);
        });
    }

    private boolean allowed(Player staff) {
        if (staff.hasPermission(ProfileCommand.PROFILE) && staff.hasPermission("staffdesk.reports")) return true;
        staff.sendMessage(settings.current().message("no-permission"));
        return false;
    }

    private void clear(UUID id) {
        Prompt prompt = prompts.get(id);
        if (prompt == null) return;
        synchronized (prompt) {
            if (prompts.remove(id, prompt)) prompt.timeout.cancel();
        }
    }

    @EventHandler public void quit(PlayerQuitEvent event) { clear(event.getPlayer().getUniqueId()); }
    void shutdown() { prompts.keySet().forEach(this::clear); }
}
