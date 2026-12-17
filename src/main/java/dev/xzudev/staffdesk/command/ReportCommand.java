package dev.xzudev.staffdesk.command;

import dev.xzudev.staffdesk.config.DeskSettings;
import dev.xzudev.staffdesk.config.SettingsService;
import dev.xzudev.staffdesk.report.*;
import org.bukkit.Server;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

public record ReportCommand(SettingsService settings, ReportStore store, Server server, Logger logger,
                            ReportWriter writer, Executor feedback) implements TabExecutor {
    private static final List<String> ACTIONS = List.of("view", "history", "claim", "unclaim", "assign", "priority", "note", "close");
    private static boolean readOnly(String action) { return action.equals("view") || action.equals("history"); }
    private static boolean allowed(CommandSender sender, String action) {
        return ACTIONS.contains(action) && (readOnly(action) || sender.hasPermission("staffdesk.reports." + (action.equals("unclaim") ? "claim" : action)));
    }
    private static boolean moderator(Player p) { return p.hasPermission("staffdesk.reports") && p.hasPermission("staffdesk.reports.claim"); }

    @Override public boolean onCommand(CommandSender sender, Command command, String alias, String[] args) {
        var m = settings.current();
        boolean submit = command.getName().equalsIgnoreCase("report");
        String response = !sender.hasPermission(submit ? "staffdesk.report" : "staffdesk.reports") ? "no-permission"
                : submit ? submit(sender, args, m) : manage(sender, args, m);
        if (response != null) sender.sendMessage(m.message(response));
        return true;
    }

    private String save(Player sender, DeskSettings m, String key, Callable<PlayerReport> transaction) {
        writer.submit(transaction).whenCompleteAsync((r, error) -> {
            if (error instanceof ReportStore.Rejected ex) {
                sender.sendMessage(m.message("report-" + ex.reason().name().toLowerCase(Locale.ROOT).replace('_', '-')));
            } else if (error != null) {
                logger.log(Level.SEVERE, "Could not persist report change", error);
                sender.sendMessage(m.message("report-storage-error"));
            } else {
                sender.sendMessage(format(m, key, r));
                if (key.equals("report-created")) {
                    String notice = format(m, "report-notify", r);
                    for (var staff : server.getOnlinePlayers()) if (staff.hasPermission("staffdesk.reports.notify")) staff.sendMessage(notice);
                }
            }
        }, feedback);
        return null;
    }

    private String submit(CommandSender sender, String[] args, DeskSettings m) {
        if (!(sender instanceof Player p)) return "report-player-only";
        if (args.length < 2) return "report-usage";
        var target = server.getPlayerExact(args[0]);
        if (target == null || !p.canSee(target)) return "report-target-missing";
        var reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).strip();
        UUID actor = p.getUniqueId(), targetId = target.getUniqueId();
        String name = p.getName(), targetName = target.getName();
        return save(p, m, "report-created", () -> store.create(actor, name, targetId, targetName, reason, m.cooldownSeconds()));
    }

    private String manage(CommandSender sender, String[] args, DeskSettings m) {
        if (args.length == 0) {
            var rows = store.newestFirst().stream().filter(r -> !r.closed()).toList();
            if (rows.isEmpty()) return "reports-empty";
            sender.sendMessage(m.message("reports-header"));
            for (var r : rows) sender.sendMessage(format(m, "report-row", r));
            return null;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (!ACTIONS.contains(action)) return "reports-usage";
        if (!allowed(sender, action)) return "no-permission";
        int required = switch (action) { case "assign", "priority", "note" -> 3; default -> 2; };
        if (args.length < required || args.length > required && !action.equals("note")) return "reports-usage";
        long id;
        try {
            if (!args[1].matches("[0-9]+")) return "report-invalid-id";
            id = Long.parseLong(args[1]);
            if (id <= 0) return "report-invalid-id";
        } catch (NumberFormatException ex) { return "report-invalid-id"; }
        if (readOnly(action)) {
            var r = store.find(id).orElse(null);
            if (r == null) return "report-not-found";
            sender.sendMessage(format(m, "report-detail", r));
            if (action.equals("history")) {
                if (r.history().isEmpty()) return "report-history-empty";
                for (var e : r.history()) sender.sendMessage(m.message("report-event").replace("{time}", e.at().toString()).replace("{actor}", e.staffId().toString()).replace("{action}", e.action().name()).replace("{detail}", e.detail()));
            }
            return null;
        }
        if (!(sender instanceof Player p)) return "report-staff-player-only";
        var actor = p.getUniqueId();
        Callable<PlayerReport> change;
        switch (action) {
            case "claim" -> {
                var mod = new PlayerReport.Moderator(actor, p.getName());
                change = () -> store.claim(id, mod);
            }
            case "unclaim" -> change = () -> store.unclaim(id, actor);
            case "assign" -> {
                var target = server.getPlayerExact(args[2]);
                if (target == null || !p.canSee(target) || !moderator(target)) return "report-moderator-missing";
                var mod = new PlayerReport.Moderator(target.getUniqueId(), target.getName());
                change = () -> store.assign(id, actor, mod);
            }
            case "priority" -> {
                PlayerReport.Priority priority;
                try { priority = PlayerReport.Priority.valueOf(args[2].toUpperCase(Locale.ROOT)); }
                catch (IllegalArgumentException ex) { return "report-invalid-priority"; }
                change = () -> store.priority(id, actor, priority);
            }
            case "note" -> {
                String text = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                change = () -> store.note(id, actor, text);
            }
            case "close" -> change = () -> store.close(id, actor);
            default -> throw new IllegalStateException(action);
        }
        return save(p, m, action.equals("close") ? "report-closed" : "report-updated", change);
    }

    private static String format(DeskSettings m, String key, PlayerReport r) {
        return m.message(key).replace("{id}", Long.toString(r.id()))
                .replace("{status}", m.messages().get(r.closed() ? "report-status-closed" : "report-status-open"))
                .replace("{priority}", r.priority().name()).replace("{assignee}", r.assignee() == null ? m.messages().getOrDefault("report-unassigned", "Unassigned") : r.assignee().name())
                .replace("{time}", r.createdAt().toString()).replace("{reporter_uuid}", r.reporterId().toString())
                .replace("{target_uuid}", r.targetId().toString()).replace("{reporter}", r.reporterName())
                .replace("{target}", r.targetName()).replace("{reason}", r.reason());
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 0) return List.of();
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        Stream<String> values;
        if (command.getName().equalsIgnoreCase("report")) {
            if (args.length != 1 || !(sender instanceof Player p) || !p.hasPermission("staffdesk.report")) return List.of();
            values = server.getOnlinePlayers().stream().filter(t -> !p.equals(t) && p.canSee(t)).map(Player::getName);
        } else {
            if (!sender.hasPermission("staffdesk.reports")) return List.of();
            String action = args[0].toLowerCase(Locale.ROOT);
            if (args.length == 1) values = ACTIONS.stream().filter(a -> allowed(sender, a) && (readOnly(a) || sender instanceof Player));
            else if (!allowed(sender, action) || !(sender instanceof Player) && !readOnly(action)) return List.of();
            else if (args.length == 2) values = store.newestFirst().stream().filter(r -> readOnly(action) || !r.closed()).map(r -> Long.toString(r.id()));
            else if (args.length == 3 && action.equals("priority")) values = Arrays.stream(PlayerReport.Priority.values()).map(p -> p.name().toLowerCase(Locale.ROOT));
            else if (args.length == 3 && action.equals("assign") && sender instanceof Player p) values = server.getOnlinePlayers().stream().filter(t -> p.canSee(t) && moderator(t)).map(Player::getName);
            else return List.of();
        }
        return values.filter(n -> n.toLowerCase(Locale.ROOT).startsWith(prefix)).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }
}
