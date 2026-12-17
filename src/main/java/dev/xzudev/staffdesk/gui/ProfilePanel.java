package dev.xzudev.staffdesk.gui;

import dev.xzudev.staffdesk.command.ProfileCommand;
import dev.xzudev.staffdesk.profile.PlayerHistory;
import dev.xzudev.staffdesk.report.PlayerReport;
import dev.xzudev.staffdesk.report.ReportStore;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Profile screens reuse the dashboard's holder, navigation and item palette. */
final class ProfilePanel {
    private final Dashboard desk;
    private final ReportStore reports;

    ProfilePanel(Dashboard desk, ReportStore reports) {
        this.desk = desk;
        this.reports = reports;
    }

    private boolean allowed(Player viewer) {
        if (viewer.hasPermission("staffdesk.reports") && viewer.hasPermission(ProfileCommand.PROFILE)) return true;
        desk.deny(viewer);
        return false;
    }

    void open(Player viewer, UUID id, String name, Consumer<Player> back) {
        if (!allowed(viewer)) return;
        var history = PlayerHistory.from(id, reports.newestFirst());
        var menu = desk.menu(viewer, "Player profile · " + name);
        desk.button(menu, 13, "profile", Material.PLAYER_HEAD, name,
                List.of(id.toString(), "Open: " + history.open(), "Closed: " + history.closed(), "Total: " + history.total()), null);
        for (boolean submitted : List.of(true, false)) {
            desk.button(menu, submitted ? 20 : 24, "history", Material.BOOK,
                    submitted ? "Reports submitted" : "Reports against", List.of("Count: " + (submitted ? history.submitted() : history.against()).size()),
                    p -> list(p, id, name, submitted, 0, back));
        }
        if (viewer.hasPermission(ProfileCommand.VIEW)) {
            desk.button(menu, 31, "player-notes", Material.WRITTEN_BOOK, "Private player notes", List.of("Read staff notes in chat."), p -> {
                p.closeInventory();
                p.performCommand("staffdesk:staffprofile " + id + " notes");
            });
        }
        desk.footer(menu, back, p -> open(p, id, name, back));
        viewer.openInventory(menu.getInventory());
    }

    private void list(Player viewer, UUID id, String name, boolean submitted, int requested, Consumer<Player> back) {
        if (!allowed(viewer)) return;
        var history = PlayerHistory.from(id, reports.newestFirst());
        var rows = submitted ? history.submitted() : history.against();
        int last = Dashboard.lastPage(rows.size()), page = Math.clamp(requested, 0, last);
        var menu = desk.menu(viewer, (submitted ? "By " : "Against ") + name + " · " + (page + 1) + "/" + (last + 1));
        int slot = 0;
        for (PlayerReport report : rows.stream().skip((long) page * 45).limit(45).toList()) {
            desk.button(menu, slot++, "entry", Material.PAPER, "#" + report.id() + " · " + (submitted ? report.targetName() : report.reporterName()),
                    Dashboard.summary(report), p -> {
                        if (allowed(p)) desk.detail(p, report.id(), report.closed(), 0, false);
                    });
        }
        if (rows.isEmpty()) desk.nav(menu, 22, "empty", Material.GLASS_PANE, null);
        if (page > 0) desk.nav(menu, 47, "previous", Material.ARROW, p -> list(p, id, name, submitted, page - 1, back));
        if (page < last) desk.nav(menu, 51, "next", Material.ARROW, p -> list(p, id, name, submitted, page + 1, back));
        desk.footer(menu, p -> open(p, id, name, back), p -> list(p, id, name, submitted, page, back));
        viewer.openInventory(menu.getInventory());
    }
}
