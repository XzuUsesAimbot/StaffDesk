package dev.xzudev.staffdesk.gui;

import dev.xzudev.staffdesk.command.ProfileCommand;
import dev.xzudev.staffdesk.config.SettingsService;
import dev.xzudev.staffdesk.report.PlayerReport;
import dev.xzudev.staffdesk.report.ReportStore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

public final class Dashboard {
    private static final int PAGE_SIZE = 45;
    private final SettingsService settings;
    private final ReportStore store;
    private final Plugin plugin;
    private final ProfilePanel profiles;
    private final ProfileSearch search;

    public Dashboard(Plugin plugin, SettingsService settings, ReportStore store) {
        this.plugin = plugin;
        this.settings = settings;
        this.store = store;
        this.profiles = new ProfilePanel(this, store);
        this.search = new ProfileSearch(plugin, settings);
        plugin.getServer().getPluginManager().registerEvents(new DeskMenu.Guard(plugin, this::deny), plugin);
    }

    void deny(Player p) {
        p.closeInventory();
        p.sendMessage(settings.current().message("no-permission"));
    }

    private String text(String key) { return settings.current().messages().get("gui-" + key); }
    static Component dashboardTitle(String title) { return Component.text(title, NamedTextColor.DARK_RED, TextDecoration.BOLD); }
    DeskMenu menu(Player p, String title) {
        var m = new DeskMenu(p, dashboardTitle(title));
        var edge = pane(Material.BLACK_STAINED_GLASS_PANE);
        var field = pane(Material.GRAY_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) m.put(i, i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8 ? edge : field, null);
        return m;
    }
    private static ItemStack pane(Material material) {
        var item = new ItemStack(material);
        item.editMeta(meta -> meta.displayName(Component.text(" ")));
        return item;
    }
    void button(DeskMenu menu, int slot, String key, Material fallback, String label, List<String> lines, Consumer<Player> action) {
        Material type = Material.matchMaterial(settings.current().messages().getOrDefault("icon-" + key, fallback.name()));
        var item = new ItemStack(type == null || !type.isItem() || type.isAir() ? fallback : type);
        var color = switch (key) {
            case "open", "claim", "confirm", "low" -> NamedTextColor.GREEN;
            case "closed" -> NamedTextColor.GRAY;
            case "refresh", "unclaim", "high" -> NamedTextColor.YELLOW;
            case "exit", "resolve", "urgent" -> NamedTextColor.RED;
            default -> NamedTextColor.AQUA;
        };
        item.editMeta(meta -> {
            meta.displayName(Component.text(label, color).decoration(TextDecoration.ITALIC, false));
            meta.lore(lines.stream().map(line -> Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)).toList());
        });
        menu.put(slot, item, action);
    }
    void nav(DeskMenu m, int slot, String key, Material icon, Consumer<Player> action) {
        button(m, slot, key, icon, text(key), List.of(), action);
    }
    void footer(DeskMenu m, Consumer<Player> back, Consumer<Player> refresh) {
        nav(m, 45, "back", Material.ARROW, back);
        nav(m, 49, "refresh", Material.SUNFLOWER, refresh);
        nav(m, 53, "exit", Material.BARRIER, Player::closeInventory);
    }
    public void open(Player p) {
        if (!p.hasPermission("staffdesk.reports")) { deny(p); return; }
        var m = menu(p, text("dashboard"));
        var rows = store.newestFirst();
        long closed = rows.stream().filter(PlayerReport::closed).count();
        for (boolean done : List.of(false, true)) {
            String key = done ? "closed" : "open";
            button(m, done ? 24 : 20, key, done ? Material.GRAY_DYE : Material.LIME_DYE, text(key),
                    List.of(text("count").replace("{count}", String.valueOf(done ? closed : rows.size() - closed)),
                            done ? "Browse resolved reports." : "Review reports awaiting action."), v -> list(v, done, 0));
        }
        if (p.hasPermission(ProfileCommand.PROFILE)) {
            button(m, 22, "profile", Material.PLAYER_HEAD, "Player profiles", List.of("Search by name or UUID in chat.", "Or select a participant in a report."), search::begin);
        }
        button(m, 39, "refresh", Material.SUNFLOWER, text("refresh"), List.of("Update both report counts."), this::open);
        button(m, 41, "exit", Material.BARRIER, text("exit"), List.of("Return to the game."), Player::closeInventory);
        p.openInventory(m.getInventory());
    }
    static int lastPage(int size) { return size == 0 ? 0 : (size - 1) / PAGE_SIZE; }
    static List<String> summary(PlayerReport r) {
        return List.of("Status: " + (r.closed() ? "Closed" : "Open"), "Assigned: " + (r.assignee() == null ? "Unassigned" : r.assignee().name()), "Priority: " + r.priority());
    }
    private void list(Player p, boolean closed, int requested) {
        var rows = store.newestFirst().stream().filter(row -> row.closed() == closed).toList();
        int last = lastPage(rows.size()), page = Math.clamp(requested, 0, last);
        var m = menu(p, text(closed ? "closed" : "open") + "  ·  " + (page + 1) + "/" + (last + 1));
        var slice = rows.stream().skip((long) page * PAGE_SIZE).limit(PAGE_SIZE).toList();
        for (int i = 0; i < slice.size(); i++) {
            var row = slice.get(i);
            var lore = new ArrayList<>(summary(row));
            lore.add("Reporter: " + row.reporterName());
            lore.add(row.createdAt().toString());
            button(m, i, "entry", Material.PAPER, "#" + row.id() + " · " + row.targetName(), lore, v -> detail(v, row.id(), closed, page, false));
        }
        if (rows.isEmpty()) nav(m, 22, "empty", Material.GLASS_PANE, null);
        if (page > 0) nav(m, 47, "previous", Material.ARROW, v -> list(v, closed, page - 1));
        if (page < last) nav(m, 51, "next", Material.ARROW, v -> list(v, closed, page + 1));
        footer(m, this::open, v -> list(v, closed, page));
        p.openInventory(m.getInventory());
    }
    private static boolean can(Player player, String action) { return player.hasPermission("staffdesk.reports." + action); }
    private static void run(Player p, String arguments) { p.performCommand("staffdesk:reports " + arguments); }
    void detail(Player p, long id, boolean closed, int page, boolean confirm) {
        var r = store.find(id).orElse(null);
        if (r == null) { list(p, closed, page); return; }
        if (confirm && !can(p, "close")) { deny(p); return; }
        var m = menu(p, text(confirm ? "confirmation" : "detail") + " #" + id);
        var lore = new ArrayList<>(summary(r));
        lore.add(text("reporter").replace("{name}", r.reporterName()));
        lore.add(text("target").replace("{name}", r.targetName()));
        lore.add(r.createdAt().toString());
        lore.add(text("reason"));
        lore.addAll(List.of(r.reason().split("(?<=\\G.{40})")));
        button(m, 22, "entry", Material.PAPER, "#" + id, lore, null);
        Consumer<Player> refresh = v -> detail(v, id, closed, page, false);
        if (!confirm) {
            if (p.hasPermission(ProfileCommand.PROFILE)) {
                button(m, 11, "profile", Material.PLAYER_HEAD, "Reporter: " + r.reporterName(), List.of("View moderation profile."), v -> profiles.open(v, r.reporterId(), r.reporterName(), refresh));
                button(m, 15, "profile", Material.PLAYER_HEAD, "Target: " + r.targetName(), List.of("View moderation profile."), v -> profiles.open(v, r.targetId(), r.targetName(), refresh));
            }
            button(m, 31, "history", Material.BOOK, "Report history", List.of("Read timestamped actions and notes in chat."), v -> { v.closeInventory(); run(v, "history " + id); });
            if (!r.closed()) {
                boolean own = r.assignee() != null && r.assignee().id().equals(p.getUniqueId());
                if (can(p, "claim") && (own || r.assignee() == null)) {
                    String action = own ? "unclaim" : "claim";
                    button(m, 19, action, own ? Material.YELLOW_DYE : Material.LIME_DYE, own ? "Release claim" : "Claim report", List.of(own ? "Return this report to the queue." : "Take responsibility for this report."), v -> { run(v, action + " " + id); refresh.accept(v); });
                }
                if (can(p, "assign")) prompt(m, 20, "assign", Material.PLAYER_HEAD, "Assign moderator", id, "Enter an online moderator's name.");
                if (can(p, "note")) prompt(m, 24, "note", Material.WRITABLE_BOOK, "Add internal note", id, "Enter a staff-only note.");
                if (can(p, "priority")) {
                    for (var priority : PlayerReport.Priority.values()) {
                        String key = priority.name().toLowerCase(Locale.ROOT);
                        Material icon = switch (priority) { case LOW -> Material.LIME_DYE; case NORMAL -> Material.LIGHT_BLUE_DYE; case HIGH -> Material.ORANGE_DYE; case URGENT -> Material.RED_DYE; };
                        button(m, 37 + priority.ordinal(), key, icon, "Priority: " + key, List.of("Set this report's priority."), v -> { run(v, "priority " + id + " " + key); refresh.accept(v); });
                    }
                }
            }
        }
        if (!r.closed() && can(p, "close")) {
            if (confirm) nav(m, 33, "confirm", Material.LIME_DYE, v -> { run(v, "close " + id); list(v, closed, page); });
            else nav(m, 33, "resolve", Material.RED_DYE, v -> detail(v, id, closed, page, true));
        }
        footer(m, confirm ? refresh : v -> list(v, closed, page), v -> detail(v, id, closed, page, confirm));
        p.openInventory(m.getInventory());
    }
    private void prompt(DeskMenu m, int slot, String action, Material icon, String label, long id, String hint) {
        button(m, slot, action, icon, label, List.of(hint, "Continue in chat."), v -> {
            if (!can(v, action)) { deny(v); return; }
            v.closeInventory();
            v.sendMessage(Component.text("#" + id + " · " + hint + " [Click to enter]", NamedTextColor.AQUA)
                    .clickEvent(ClickEvent.suggestCommand("/staffdesk:reports " + action + " " + id + " ")));
        });
    }
    public void shutdown() {
        search.shutdown();
        for (var player : plugin.getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof DeskMenu) player.closeInventory();
        }
    }
}
