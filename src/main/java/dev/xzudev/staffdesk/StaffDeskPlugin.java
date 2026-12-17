package dev.xzudev.staffdesk;

import dev.xzudev.staffdesk.command.ProfileCommand;
import dev.xzudev.staffdesk.command.ReportCommand;
import dev.xzudev.staffdesk.command.StaffDeskCommand;
import dev.xzudev.staffdesk.config.SettingsService;
import dev.xzudev.staffdesk.gui.Dashboard;
import dev.xzudev.staffdesk.profile.PlayerNoteStore;
import dev.xzudev.staffdesk.report.ReportStore;
import dev.xzudev.staffdesk.report.ReportWriter;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;

public final class StaffDeskPlugin extends JavaPlugin {
    private Dashboard dashboard;
    private ReportWriter writer;
    private final ConcurrentLinkedQueue<Runnable> feedback = new ConcurrentLinkedQueue<>();

    @Override
    public void onEnable() {
        String version = getPluginMeta().getVersion();
        try {
            Path directory = getDataFolder().toPath();
            saveDefaultConfig();
            if (Files.notExists(directory.resolve("messages.yml"))) saveResource("messages.yml", false);
            SettingsService settings = new SettingsService(directory);
            Clock clock = Clock.systemUTC();
            ReportStore store = new ReportStore(directory, clock);
            PlayerNoteStore notes = new PlayerNoteStore(directory, clock);
            writer = new ReportWriter();
            ReportCommand reporting = new ReportCommand(settings, store, getServer(), getLogger(), writer, feedback::add);
            getServer().getScheduler().runTaskTimer(this, this::deliverFeedback, 1L, 1L);
            dashboard = new Dashboard(this, settings, store);
            register("staffdesk", new StaffDeskCommand(settings, version, getLogger(), dashboard::open));
            var profile = new ProfileCommand(getServer(), store, notes, getLogger(), writer, feedback::add);
            getServer().getPluginManager().registerEvents(profile.lookup(), this);
            register("staffprofile", profile);
            register("report", reporting);
            register("reports", reporting);
            getLogger().info("StaffDesk " + version + " ready. Settings, reports and player notes loaded.");
        } catch (IOException | InvalidConfigurationException | RuntimeException ex) {
            getLogger().log(Level.SEVERE, "StaffDesk initialization failed; disabling plugin.", ex);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    private void deliverFeedback() {
        for (Runnable task; (task = feedback.poll()) != null;) task.run();
    }

    private void register(String name, TabExecutor handler) {
        PluginCommand command = Objects.requireNonNull(getCommand(name), "Missing " + name + " command in plugin.yml");
        command.setExecutor(handler);
        command.setTabCompleter(handler);
    }

    @Override
    public void onDisable() {
        if (writer != null) writer.close();
        deliverFeedback();
        if (dashboard != null) dashboard.shutdown();
        getLogger().info("StaffDesk stopped.");
    }
}
