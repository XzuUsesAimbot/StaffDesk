package dev.xzudev.staffdesk;

import dev.xzudev.staffdesk.command.StaffDeskCommand;
import dev.xzudev.staffdesk.config.SettingsService;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.logging.Level;

public final class StaffDeskPlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        String version = getPluginMeta().getVersion();
        try {
            Path directory = getDataFolder().toPath();
            saveDefaultConfig();
            if (Files.notExists(directory.resolve("messages.yml"))) saveResource("messages.yml", false);
            SettingsService settings = new SettingsService(directory);
            StaffDeskCommand handler = new StaffDeskCommand(settings, version, getLogger());
            PluginCommand command = Objects.requireNonNull(getCommand("staffdesk"), "Missing staffdesk command in plugin.yml");
            command.setExecutor(handler);
            command.setTabCompleter(handler);
            getLogger().info("StaffDesk " + version + " ready. Settings loaded and /staffdesk registered.");
        } catch (IOException | InvalidConfigurationException | RuntimeException ex) {
            getLogger().log(Level.SEVERE, "StaffDesk initialization failed; disabling plugin.", ex);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        getLogger().info("StaffDesk stopped.");
    }
}
