package dev.xzudev.staffdesk.gui;

import dev.xzudev.staffdesk.config.SettingsService;
import dev.xzudev.staffdesk.report.PlayerReport;
import dev.xzudev.staffdesk.report.ReportStore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;

public final class Dashboard {
    private static final int PAGE_SIZE = 45;
    private final SettingsService settings;
    private final ReportStore store;
    private final Plugin plugin;

    public Dashboard(Plugin plugin, SettingsService settings, ReportStore store) {
        this.plugin = plugin;
        this.settings = settings;
        this.store = store;
        plugin.getServer().getPluginManager().registerEvents(new DeskMenu.Guard(plugin, this::deny), plugin);
    }

    private void deny(Player p) {
        p.closeInventory();
        p.sendMessage(settings.current().message("no-permission"));
    }

    private String text(String key) { return settings.current().messages().get("gui-" + key); }
    private DeskMenu menu(Player p, String title) { return new DeskMenu(p, Component.text(title)); }

    static Component dashboardTitle(String title) {
        return Component.text(title, NamedTextColor.DARK_RED, TextDecoration.BOLD);
    }

    private static ItemStack pane(Material material) {
        var item = new ItemStack(material);
        item.editMeta(meta -> meta.displayName(Component.text(" ")));
        return item;
    }

    private static void decorate(DeskMenu menu) {
        var edge = pane(Material.BLACK_STAINED_GLASS_PANE);
        var field = pane(Material.GRAY_STAINED_GLASS_PANE);
        for (int slot = 0; slot < menu.getInventory().getSize(); slot++) {
            boolean border = slot < 9 || slot >= 45 || slot % 9 == 0 || slot % 9 == 8;
            menu.put(slot, border ? edge : field, null);
        }
    }

    private void button(DeskMenu menu, int slot, String key, Material fallback, String label, List<String> lines, Consumer<Player> action) {
        Material type = Material.matchMaterial(settings.current().messages().getOrDefault("icon-" + key, fallback.name()));
        var item = new ItemStack(type == null || !type.isItem() || type.isAir() ? fallback : type);
        var color = switch (key) {
            case "open" -> NamedTextColor.GREEN;
            case "closed" -> NamedTextColor.GRAY;
            case "refresh" -> NamedTextColor.YELLOW;
            case "exit" -> NamedTextColor.RED;
            default -> NamedTextColor.AQUA;
        };
        item.editMeta(meta -> {
            meta.displayName(Component.text(label, color).decoration(TextDecoration.ITALIC, false));
            meta.lore(lines.stream().map(line -> Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)).toList());
        });
        menu.put(slot, item, action);
    }

    private void nav(DeskMenu m, int slot, String key, Material icon, Consumer<Player> action) {
        button(m, slot, key, icon, text(key), List.of(), action);
    }

    private void footer(DeskMenu m, Consumer<Player> back, Consumer<Player> refresh) {
        nav(m, 45, "back", Material.ARROW, back);
        nav(m, 49, "refresh", Material.SUNFLOWER, refresh);
        nav(m, 53, "exit", Material.BARRIER, Player::closeInventory);
    }

    public void open(Player p) {
        if (!p.hasPermission("staffdesk.reports")) { deny(p); return; }
        var m = new DeskMenu(p, dashboardTitle(text("dashboard")));
        decorate(m);
        var rows = store.newestFirst();
        long closed = rows.stream().filter(PlayerReport::closed).count();
        for (boolean done : List.of(false, true)) {
            String key = done ? "closed" : "open";
            button(m, done ? 24 : 20, key, done ? Material.GRAY_DYE : Material.LIME_DYE, text(key),
                    List.of(text("count").replace("{count}", String.valueOf(done ? closed : rows.size() - closed)),
                            done ? "Browse resolved reports." : "Review reports awaiting action."), v -> list(v, done, 0));
        }
        button(m, 39, "refresh", Material.SUNFLOWER, text("refresh"), List.of("Update both report counts."), this::open);
        button(m, 41, "exit", Material.BARRIER, text("exit"), List.of("Return to the game."), Player::closeInventory);
        p.openInventory(m.getInventory());
    }

    static int lastPage(int size) { return size == 0 ? 0 : (size - 1) / PAGE_SIZE; }

    private void list(Player p, boolean closed, int requested) {
        var rows = store.newestFirst().stream().filter(row -> row.closed() == closed).toList();
        int last = lastPage(rows.size()), page = Math.clamp(requested, 0, last);
        var m = menu(p, text(closed ? "closed" : "open") + "  ·  " + (page + 1) + "/" + (last + 1));
        var slice = rows.stream().skip((long) page * PAGE_SIZE).limit(PAGE_SIZE).toList();
        for (int i = 0; i < slice.size(); i++) {
            var row = slice.get(i);
            button(m, i, "entry", Material.PAPER, "#" + row.id() + " · " + row.targetName(), List.of(row.reporterName(), row.createdAt().toString()), v -> detail(v, row.id(), closed, page, false));
        }
        if (rows.isEmpty()) nav(m, 22, "empty", Material.GLASS_PANE, null);
        if (page > 0) nav(m, 47, "previous", Material.ARROW, v -> list(v, closed, page - 1));
        if (page < last) nav(m, 51, "next", Material.ARROW, v -> list(v, closed, page + 1));
        footer(m, this::open, v -> list(v, closed, page));
        p.openInventory(m.getInventory());
    }

    private void detail(Player p, long id, boolean closed, int page, boolean confirm) {
        var row = store.find(id).orElse(null);
        if (row == null) { list(p, closed, page); return; }
        if (confirm && !p.hasPermission("staffdesk.reports.close")) { deny(p); return; }
        var m = menu(p, text(confirm ? "confirmation" : "detail") + " #" + id);
        var lore = new ArrayList<String>();
        lore.add(text(row.closed() ? "closed" : "open"));
        lore.add(text("reporter").replace("{name}", row.reporterName()));
        lore.add(text("target").replace("{name}", row.targetName()));
        lore.add(row.createdAt().toString());
        lore.add(text("reason"));
        lore.addAll(List.of(row.reason().split("(?<=\\G.{40})")));
        button(m, 22, "entry", Material.PAPER, "#" + id, lore, null);
        if (!row.closed() && p.hasPermission("staffdesk.reports.close")) {
            if (confirm) nav(m, 33, "confirm", Material.LIME_DYE, v -> close(v, id, page));
            else nav(m, 33, "resolve", Material.RED_DYE, v -> detail(v, id, closed, page, true));
        }
        footer(m, confirm ? v -> detail(v, id, closed, page, false) : v -> list(v, closed, page), v -> detail(v, id, closed, page, confirm));
        p.openInventory(m.getInventory());
    }

    private void close(Player p, long id, int page) {
        if (!p.hasPermission("staffdesk.reports") || !p.hasPermission("staffdesk.reports.close")) { deny(p); return; }
        try {
            store.close(id);
            p.sendMessage(settings.current().message("report-closed").replace("{id}", Long.toString(id)));
        } catch (ReportStore.Rejected ex) {
            p.sendMessage(settings.current().message(ex.reason() == ReportStore.Rejection.ALREADY_CLOSED ? "report-already-closed" : "report-not-found"));
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not persist report closure", ex);
            p.sendMessage(settings.current().message("report-storage-error"));
        }
        list(p, false, page);
    }

    public void shutdown() {
        for (var player : plugin.getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof DeskMenu) player.closeInventory();
        }
    }
}
