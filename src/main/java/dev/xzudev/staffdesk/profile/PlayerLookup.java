package dev.xzudev.staffdesk.profile;

import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import java.util.*;

/** Main-thread index, lazily seeded on the first offline cache miss. */
public final class PlayerLookup implements Listener {
    private final Server server;
    private final Map<String, UUID> ids = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    private boolean seeded;

    public PlayerLookup(Server server) { this.server = server; }

    void remember(OfflinePlayer player) {
        if (player.getName() == null) return;
        String name = player.getName().toLowerCase(Locale.ROOT);
        UUID id = player.getUniqueId();
        String old = names.put(id, name);
        if (old != null) ids.remove(old, id);
        ids.put(name, id);
    }

    @EventHandler public void join(PlayerJoinEvent event) { remember(event.getPlayer()); }

    public OfflinePlayer byName(String input) {
        var online = server.getPlayerExact(input);
        if (online != null) return online;
        var cached = server.getOfflinePlayerIfCached(input);
        if (matches(cached, input)) return cached;
        if (!seeded) {
            for (var known : server.getOfflinePlayers()) if (!names.containsKey(known.getUniqueId())) remember(known);
            seeded = true;
        }
        UUID id = ids.get(input.toLowerCase(Locale.ROOT));
        var known = id == null ? null : server.getOfflinePlayer(id);
        return matches(known, input) ? known : null;
    }

    private static boolean matches(OfflinePlayer player, String name) {
        return player != null && name.equalsIgnoreCase(player.getName()) && (player.isOnline() || player.hasPlayedBefore());
    }
}
