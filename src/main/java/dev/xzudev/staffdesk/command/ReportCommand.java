package dev.xzudev.staffdesk.command;

import dev.xzudev.staffdesk.config.DeskSettings;
import dev.xzudev.staffdesk.config.SettingsService;
import dev.xzudev.staffdesk.report.PlayerReport;
import dev.xzudev.staffdesk.report.ReportStore;
import org.bukkit.Server;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

public record ReportCommand(SettingsService settings, ReportStore store, Server server, Logger logger) implements TabExecutor {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String alias, String[] args) {
        var m = settings.current();
        String response;
        try {
            boolean submit = command.getName().equalsIgnoreCase("report");
            if (!sender.hasPermission(submit ? "staffdesk.report" : "staffdesk.reports")) response = "no-permission";
            else response = submit ? submit(sender, args, m) : manage(sender, args, m);
        } catch (ReportStore.Rejected ex) {
            response = "report-" + ex.reason().name().toLowerCase(Locale.ROOT).replace('_', '-');
        } catch (IOException ex) {
            logger.log(Level.SEVERE, "Could not persist report change", ex);
            response = "report-storage-error";
        }
        if (response != null) sender.sendMessage(m.message(response));
        return true;
    }

    private String submit(CommandSender sender, String[] args, DeskSettings m) throws IOException, ReportStore.Rejected {
        if (!(sender instanceof Player p)) return "report-player-only";
        if (args.length < 2) return "report-usage";
        var target = server.getPlayerExact(args[0]);
        if (target == null || !p.canSee(target)) return "report-target-missing";
        var reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).strip();
        var r = store.create(p.getUniqueId(), p.getName(), target.getUniqueId(), target.getName(), reason, m.cooldownSeconds());
        p.sendMessage(format(m, "report-created", r));
        String notice = format(m, "report-notify", r);
        for (var staff : server.getOnlinePlayers()) if (staff.hasPermission("staffdesk.reports.notify")) staff.sendMessage(notice);
        return null;
    }

    private String manage(CommandSender sender, String[] args, DeskSettings m) throws IOException, ReportStore.Rejected {
        if (args.length == 0) {
            var rows = store.newestFirst().stream().filter(r -> !r.closed()).toList();
            if (rows.isEmpty()) return "reports-empty";
            sender.sendMessage(m.message("reports-header"));
            for (var r : rows) sender.sendMessage(format(m, "report-row", r));
            return null;
        }
        boolean close = args[0].equalsIgnoreCase("close");
        if (args.length != 2 || !(close || args[0].equalsIgnoreCase("view"))) return "reports-usage";
        if (close && !sender.hasPermission("staffdesk.reports.close")) return "no-permission";
        long id;
        try {
            if (!args[1].matches("[0-9]+")) return "report-invalid-id";
            id = Long.parseLong(args[1]);
            if (id <= 0) return "report-invalid-id";
        } catch (NumberFormatException ex) { return "report-invalid-id"; }
        var r = close ? store.close(id) : store.find(id).orElse(null);
        if (r == null) return "report-not-found";
        sender.sendMessage(format(m, close ? "report-closed" : "report-detail", r));
        return null;
    }

    private static String format(DeskSettings m, String key, PlayerReport r) {
        return m.message(key).replace("{id}", Long.toString(r.id()))
                .replace("{status}", m.messages().get(r.closed() ? "report-status-closed" : "report-status-open"))
                .replace("{time}", r.createdAt().toString()).replace("{reporter_uuid}", r.reporterId().toString())
                .replace("{target_uuid}", r.targetId().toString()).replace("{reporter}", r.reporterName())
                .replace("{target}", r.targetName()).replace("{reason}", r.reason());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 0) return List.of();
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (command.getName().equalsIgnoreCase("report")) {
            if (args.length != 1 || !(sender instanceof Player p) || !p.hasPermission("staffdesk.report")) return List.of();
            return server.getOnlinePlayers().stream().filter(t -> !p.equals(t) && p.canSee(t)).map(Player::getName)
                    .filter(n -> n.toLowerCase(Locale.ROOT).startsWith(prefix)).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
        if (!sender.hasPermission("staffdesk.reports")) return List.of();
        boolean canClose = sender.hasPermission("staffdesk.reports.close");
        if (args.length == 1) return (canClose ? List.of("view", "close") : List.of("view")).stream().filter(s -> s.startsWith(prefix)).toList();
        boolean close = args[0].equalsIgnoreCase("close");
        if (args.length != 2 || !(args[0].equalsIgnoreCase("view") || close && canClose)) return List.of();
        return store.newestFirst().stream().filter(r -> !close || !r.closed()).map(r -> Long.toString(r.id())).filter(s -> s.startsWith(prefix)).toList();
    }
}
