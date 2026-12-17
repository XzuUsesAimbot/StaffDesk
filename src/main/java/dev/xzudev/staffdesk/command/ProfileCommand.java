package dev.xzudev.staffdesk.command;

import dev.xzudev.staffdesk.profile.*;
import dev.xzudev.staffdesk.report.PlayerReport;
import dev.xzudev.staffdesk.report.ReportStore;
import dev.xzudev.staffdesk.report.ReportWriter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.IntFunction;
import java.util.logging.*;
import java.util.regex.Pattern;

public record ProfileCommand(Server server, ReportStore reports, PlayerNoteStore notes, Logger logger,
                             ReportWriter writer, Executor feedback, PlayerLookup lookup) implements TabExecutor {
    public ProfileCommand(Server server, ReportStore reports, PlayerNoteStore notes, Logger logger, ReportWriter writer, Executor feedback) {
        this(server, reports, notes, logger, writer, feedback, new PlayerLookup(server));
    }
    public static final String PROFILE = "staffdesk.profile", VIEW = PROFILE + ".notes.view", ADD = PROFILE + ".notes.add";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Component RULE = Component.text("──────────────────────────────", NamedTextColor.DARK_GRAY);
    private static final int PAGE_SIZE = 8;

    public static boolean validQuery(String input) {
        if (NAME.matcher(input).matches()) return true;
        try { return UUID.fromString(input).toString().equalsIgnoreCase(input); }
        catch (IllegalArgumentException ex) { return false; }
    }

    private OfflinePlayer resolve(String input) {
        if (NAME.matcher(input).matches()) return lookup.byName(input);
        var player = server.getOfflinePlayer(UUID.fromString(input));
        return player != null && (player.isOnline() || player.hasPlayedBefore()) ? player : null;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PROFILE)) { sender.sendMessage("No permission."); return true; }
        if (args.length == 0) return false;
        String action = args.length == 1 ? "profile" : args[1].toLowerCase(Locale.ROOT);
        if (args.length > 1 && !List.of("history", "notes", "addnote").contains(action)) return false;
        String permission = switch (action) { case "notes" -> VIEW; case "addnote" -> ADD; default -> "staffdesk.reports"; };
        if (!sender.hasPermission(permission)) { sender.sendMessage("No permission."); return true; }
        if (action.equals("addnote") ? args.length < 3 : args.length > 3) return false;
        int page = 1;
        if (!action.equals("addnote") && args.length == 3) {
            try { page = Integer.parseInt(args[2]); } catch (NumberFormatException ex) { page = 0; }
            if (page < 1) { sender.sendMessage("Enter a positive page number."); return true; }
        }
        if (!validQuery(args[0])) { sender.sendMessage("Enter a player name or a full UUID."); return true; }
        OfflinePlayer target = resolve(args[0]);
        if (target == null) { sender.sendMessage("No previously joined player found. Try their UUID."); return true; }
        UUID id = target.getUniqueId();
        switch (action) {
            case "addnote" -> {
                if (!(sender instanceof Player staff)) { sender.sendMessage("Add notes in game so your staff UUID can be recorded."); return true; }
                var author = new PlayerReport.Moderator(staff.getUniqueId(), staff.getName());
                String text = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                writer.submit(() -> notes.add(id, author, text)).whenCompleteAsync((note, error) -> {
                    if (error == null) sender.sendMessage("Player note saved.");
                    else if (error instanceof IllegalArgumentException) sender.sendMessage("Use 1–" + PlayerNoteStore.MAX_LENGTH + " printable characters.");
                    else {
                        logger.log(Level.SEVERE, "Could not save player note", error);
                        sender.sendMessage("Player note could not be saved.");
                    }
                }, feedback);
            }
            case "notes" -> showNotes(sender, id, page);
            case "history" -> {
                var h = PlayerHistory.from(id, reports.newestFirst());
                sender.sendMessage(heading("Player report history"));
                sender.sendMessage(field("Reports submitted", h.submitted().size(), NamedTextColor.WHITE));
                sender.sendMessage(field("Reports against player", h.against().size(), NamedTextColor.WHITE));
                showPage(sender, id, action, page, h.total(), i -> {
                    boolean submitted = i < h.submitted().size();
                    var r = submitted ? h.submitted().get(i) : h.against().get(i - h.submitted().size());
                    return Component.text((submitted ? "Submitted #" + r.id() + " against " + r.targetName() : "Received #" + r.id() + " from " + r.reporterName()) + status(r), NamedTextColor.WHITE);
                });
            }
            default -> showProfile(sender, target);
        }
        return true;
    }
    private static Component field(String label, Object value, NamedTextColor color) {
        return Component.text("  " + label + ": ", NamedTextColor.GRAY).append(Component.text(value.toString(), color));
    }
    private static Component heading(String text) { return Component.text(text, NamedTextColor.DARK_RED, TextDecoration.BOLD); }
    private void showNotes(CommandSender sender, UUID id, int page) {
        var rows = notes.newestFirst(id);
        sender.sendMessage(heading("Staff notes"));
        if (rows.isEmpty()) sender.sendMessage(Component.text("  No staff notes recorded.", NamedTextColor.GRAY));
        showPage(sender, id, "notes", page, rows.size(), i -> {
            var n = rows.get(i);
            return field(n.at() + " · " + n.author().name(), n.text(), NamedTextColor.WHITE);
        });
    }
    static void showPage(CommandSender sender, UUID id, String section, int page, int size, IntFunction<Component> row) {
        int pages = 1 + Math.max(0, size - 1) / PAGE_SIZE;
        if (page > pages) { sender.sendMessage("Page not found. Last page: " + pages); return; }
        int start = (page - 1) * PAGE_SIZE;
        for (int i = 0; i < Math.min(PAGE_SIZE, size - start); i++) sender.sendMessage(row.apply(start + i));
        String base = "/staffdesk:staffprofile " + id + " " + section + " ";
        Component nav = Component.text("Page " + page + "/" + pages, NamedTextColor.GRAY);
        if (page > 1) nav = nav.appendSpace().append(action("Previous", ClickEvent.runCommand(base + (page - 1))));
        if (page < pages) nav = nav.appendSpace().append(action("Next", ClickEvent.runCommand(base + (page + 1))));
        sender.sendMessage(nav);
    }
    private static Component action(String label, ClickEvent click) {
        return Component.text("[" + label + "]", NamedTextColor.AQUA).clickEvent(click);
    }
    private static boolean visible(CommandSender sender, Player online) {
        return online != null && (!(sender instanceof Player viewer) || viewer.canSee(online));
    }
    static Component profileStatus(CommandSender sender, OfflinePlayer target) {
        boolean online = visible(sender, target.getPlayer());
        return field("Status", online ? "Online" : "Offline", online ? NamedTextColor.GREEN : NamedTextColor.GRAY);
    }
    private void showProfile(CommandSender sender, OfflinePlayer target) {
        UUID id = target.getUniqueId();
        var h = PlayerHistory.from(id, reports.newestFirst());
        sender.sendMessage(RULE);
        sender.sendMessage(heading("StaffDesk | Player Profile"));
        sender.sendMessage(field("Username", Objects.toString(target.getName(), "Unknown"), NamedTextColor.WHITE));
        sender.sendMessage(profileStatus(sender, target));
        sender.sendMessage(Component.text("Report summary", NamedTextColor.GOLD));
        sender.sendMessage(field("Open", h.open(), NamedTextColor.GREEN));
        sender.sendMessage(field("Closed", h.closed(), NamedTextColor.WHITE));
        sender.sendMessage(field("Total", h.total(), NamedTextColor.WHITE));
        sender.sendMessage(field("Submitted by player", h.submitted().size(), NamedTextColor.WHITE));
        sender.sendMessage(field("Against player", h.against().size(), NamedTextColor.WHITE));
        if (sender.hasPermission(VIEW)) showNotes(sender, id, 1);
        if (sender instanceof Player) {
            String base = "/staffdesk:staffprofile " + id;
            Component buttons = action("View History", ClickEvent.runCommand(base + " history"));
            if (sender.hasPermission(ADD)) buttons = buttons.appendSpace().append(action("Add Note", ClickEvent.suggestCommand(base + " addnote ")));
            sender.sendMessage(buttons.appendSpace().append(action("Dashboard", ClickEvent.runCommand("/staffdesk:staffdesk gui"))));
        }
        sender.sendMessage(RULE);
    }
    private static String status(PlayerReport r) { return r.closed() ? " [closed]" : " [open]"; }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PROFILE)) return List.of();
        var options = new ArrayList<String>();
        if (args.length == 1) server.getOnlinePlayers().stream().filter(p -> visible(sender, p)).map(Player::getName).forEach(options::add);
        else if (args.length == 2) {
            if (sender.hasPermission("staffdesk.reports")) options.add("history");
            if (sender.hasPermission(VIEW)) options.add("notes");
            if (sender instanceof Player && sender.hasPermission(ADD)) options.add("addnote");
        } else return List.of();
        return options.stream().filter(s -> s.regionMatches(true, 0, args[args.length-1], 0, args[args.length-1].length())).sorted().toList();
    }
}
