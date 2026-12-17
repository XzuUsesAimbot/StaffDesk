package dev.xzudev.staffdesk.command;

import dev.xzudev.staffdesk.config.DeskSettings;
import dev.xzudev.staffdesk.config.SettingsService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class StaffDeskCommand implements TabExecutor {
    private final SettingsService settings;
    private final String version;
    private final Logger logger;
    private final Consumer<Player> openDashboard;

    public StaffDeskCommand(SettingsService settings, String version, Logger logger, Consumer<Player> openDashboard) {
        this.settings = settings;
        this.version = version;
        this.logger = logger;
        this.openDashboard = openDashboard;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String alias, String[] args) {
        DeskSettings messages = settings.current();
        var parsed = DeskAction.parse(args);
        if (parsed.isEmpty()) {
            sender.sendMessage(messages.message("invalid-command"));
            return true;
        }
        DeskAction action = parsed.get();
        if (!sender.hasPermission(action.permission())) {
            sender.sendMessage(messages.message("no-permission"));
            return true;
        }
        switch (action) {
            case GUI -> {
                if (sender instanceof Player player) openDashboard.accept(player);
                else sender.sendMessage(messages.message("gui-player-only"));
            }
            case HELP -> {
                sender.sendMessage(messages.message("help-header"));
                for (String label : DeskAction.visible("", sender::hasPermission)) {
                    sender.sendMessage(messages.message("help-" + label));
                }
                if (sender.hasPermission(ProfileCommand.PROFILE)) {
                    if (sender.hasPermission("staffdesk.reports")) sender.sendMessage("/staffprofile <player|uuid> history - Show reports by and against this player.");
                    if (sender.hasPermission(ProfileCommand.VIEW)) sender.sendMessage("/staffprofile <player|uuid> notes - Read confidential player notes.");
                    if (sender instanceof Player && sender.hasPermission(ProfileCommand.ADD)) sender.sendMessage("/staffprofile <player|uuid> addnote <text> - Save a confidential player note.");
                }
            }
            case VERSION -> sender.sendMessage(messages.message("version").replace("{version}", version));
            case RELOAD -> {
                try {
                    settings.reload();
                    sender.sendMessage(settings.current().message("reloaded"));
                } catch (IOException | InvalidConfigurationException ex) {
                    logger.log(Level.WARNING, "Could not reload StaffDesk settings; retaining previous settings.", ex);
                    sender.sendMessage(messages.message("reload-failed"));
                }
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 ? DeskAction.visible(args[0], sender::hasPermission) : List.of();
    }
}
