package dev.xzudev.staffdesk.command;

import dev.xzudev.staffdesk.profile.PlayerHistory;
import dev.xzudev.staffdesk.profile.PlayerNoteStore;
import dev.xzudev.staffdesk.report.PlayerReport;
import dev.xzudev.staffdesk.report.ReportStore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.io.IOException;
import java.util.*;
import java.util.logging.*;
import java.util.regex.Pattern;

public record ProfileCommand(Server server, ReportStore reports, PlayerNoteStore notes, Logger logger) implements TabExecutor {
    public static final String PROFILE = "staffdesk.profile", VIEW = PROFILE + ".notes.view", ADD = PROFILE + ".notes.add";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Component RULE = Component.text("──────────────────────────────", NamedTextColor.DARK_GRAY);

    public static boolean validQuery(String input) {
        if (NAME.matcher(input).matches()) return true;
        try { return UUID.fromString(input).toString().equalsIgnoreCase(input); }
        catch (IllegalArgumentException ex) { return false; }
    }

    private OfflinePlayer resolve(String input) {
        OfflinePlayer player;
        if (NAME.matcher(input).matches()) {
            player = server.getPlayerExact(input);
            if (player == null) player = server.getOfflinePlayerIfCached(input);
            if (player == null) {
                for (var known : server.getOfflinePlayers()) {
                    if (input.equalsIgnoreCase(known.getName()) && known.hasPlayedBefore()) return known;
                }
            }
        } else player = server.getOfflinePlayer(UUID.fromString(input));
        return player != null && (player.isOnline() || player.hasPlayedBefore()) ? player : null;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PROFILE)) { sender.sendMessage("No permission."); return true; }
        if (args.length == 0) return false;
        String action = args.length == 1 ? "profile" : args[1].toLowerCase(Locale.ROOT);
        if (args.length > 1 && !List.of("history", "notes", "addnote").contains(action)) return false;
        String permission = switch (action) { case "notes" -> VIEW; case "addnote" -> ADD; default -> "staffdesk.reports"; };
        if (!sender.hasPermission(permission)) { sender.sendMessage("No permission."); return true; }
        if (action.equals("addnote") ? args.length < 3 : args.length > 2) return false;
        if (!validQuery(args[0])) { sender.sendMessage("Enter a player name or a full UUID."); return true; }
        OfflinePlayer target = resolve(args[0]);
        if (target == null) { sender.sendMessage("No previously joined player found. Try their UUID."); return true; }
        UUID id = target.getUniqueId();
        switch (action) {
            case "addnote" -> {
                if (!(sender instanceof Player staff)) { sender.sendMessage("Add notes in game so your staff UUID can be recorded."); return true; }
                try {
                    notes.add(id, new PlayerReport.Moderator(staff.getUniqueId(), staff.getName()), String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
                    sender.sendMessage("Player note saved.");
                } catch (IllegalArgumentException ex) { sender.sendMessage("Use 1–" + PlayerNoteStore.MAX_LENGTH + " printable characters."); }
                catch (IOException ex) { logger.log(Level.SEVERE, "Could not save player note", ex); sender.sendMessage("Player note could not be saved."); }
            }
            case "notes" -> showNotes(sender, id);
            case "history" -> {
                var h = PlayerHistory.from(id, reports.newestFirst());
                sender.sendMessage("Reports submitted: " + h.submitted().size());
                for (var r : h.submitted()) sender.sendMessage("Submitted #" + r.id() + " against " + r.targetName() + status(r));
                sender.sendMessage("Reports against player: " + h.against().size());
                for (var r : h.against()) sender.sendMessage("Received #" + r.id() + " from " + r.reporterName() + status(r));
            }
            default -> showProfile(sender, target);
        }
        return true;
    }
    private static Component field(String label, Object value, NamedTextColor color) {
        return Component.text("  " + label + ": ", NamedTextColor.GRAY).append(Component.text(value.toString(), color));
    }
    private void showNotes(CommandSender sender, UUID id) {
        var rows = notes.newestFirst(id);
        sender.sendMessage(Component.text("Staff notes", NamedTextColor.GOLD));
        if (rows.isEmpty()) sender.sendMessage(Component.text("  No staff notes recorded.", NamedTextColor.GRAY));
        for (var n : rows) sender.sendMessage(field(n.at() + " · " + n.author().name(), n.text(), NamedTextColor.WHITE));
    }
    private static Component action(String label, ClickEvent click) {
        return Component.text("[" + label + "]", NamedTextColor.AQUA).clickEvent(click);
    }
    private void showProfile(CommandSender sender, OfflinePlayer target) {
        UUID id = target.getUniqueId();
        var h = PlayerHistory.from(id, reports.newestFirst());
        sender.sendMessage(RULE);
        sender.sendMessage(Component.text("StaffDesk | Player Profile", NamedTextColor.DARK_RED, TextDecoration.BOLD));
        sender.sendMessage(field("Username", Objects.toString(target.getName(), "Unknown"), NamedTextColor.WHITE));
        sender.sendMessage(field("Status", target.isOnline() ? "Online" : "Offline", target.isOnline() ? NamedTextColor.GREEN : NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Report summary", NamedTextColor.GOLD));
        sender.sendMessage(field("Open", h.open(), NamedTextColor.GREEN));
        sender.sendMessage(field("Closed", h.closed(), NamedTextColor.WHITE));
        sender.sendMessage(field("Total", h.total(), NamedTextColor.WHITE));
        sender.sendMessage(field("Submitted by player", h.submitted().size(), NamedTextColor.WHITE));
        sender.sendMessage(field("Against player", h.against().size(), NamedTextColor.WHITE));
        if (sender.hasPermission(VIEW)) showNotes(sender, id);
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
        if (args.length == 1) server.getOnlinePlayers().stream().filter(p -> !(sender instanceof Player viewer) || viewer.canSee(p)).map(Player::getName).forEach(options::add);
        else if (args.length == 2) {
            if (sender.hasPermission("staffdesk.reports")) options.add("history");
            if (sender.hasPermission(VIEW)) options.add("notes");
            if (sender instanceof Player && sender.hasPermission(ADD)) options.add("addnote");
        } else return List.of();
        return options.stream().filter(s -> s.regionMatches(true, 0, args[args.length-1], 0, args[args.length-1].length())).sorted().toList();
    }
}
