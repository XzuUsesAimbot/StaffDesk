package dev.xzudev.staffdesk.config;

import org.bukkit.configuration.InvalidConfigurationException;

import java.io.IOException;
import java.nio.file.Path;

/** Owns the active configuration shared by plugin modules. */
public final class SettingsService {
    private final Path directory;
    private volatile DeskSettings current;

    public SettingsService(Path directory) throws IOException, InvalidConfigurationException {
        this.directory = directory;
        reload();
    }

    public DeskSettings current() {
        return current;
    }

    public void reload() throws IOException, InvalidConfigurationException {
        current = DeskSettings.load(directory);
    }
}
