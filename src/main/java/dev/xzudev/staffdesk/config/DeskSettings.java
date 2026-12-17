package dev.xzudev.staffdesk.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Immutable snapshot: callers replace it only after both files validate. */
public record DeskSettings(String prefix, Map<String, String> messages, int cooldownSeconds, int searchTimeoutSeconds) {
    private static final List<String> REQUIRED = List.of("help-header", "help-help", "help-version",
            "help-reload", "version", "reloaded", "reload-failed", "no-permission", "invalid-command");

    public DeskSettings {
        messages = Map.copyOf(messages);
    }

    public DeskSettings(String prefix, Map<String, String> messages, int cooldownSeconds) {
        this(prefix, messages, cooldownSeconds, 30);
    }

    public static DeskSettings load(Path directory) throws IOException, InvalidConfigurationException {
        var config = read(directory.resolve("config.yml"));
        String prefix = string(config, "message-prefix", "config.yml");
        Object cooldown = config.get("report-cooldown-seconds", 60);
        if (!(cooldown instanceof Integer seconds) || seconds < 0) {
            throw new InvalidConfigurationException("config.yml: report-cooldown-seconds must be a nonnegative integer");
        }
        Object timeout = config.get("profile-search-timeout-seconds", 30);
        if (!(timeout instanceof Integer searchSeconds) || searchSeconds < 1) {
            throw new InvalidConfigurationException("config.yml: profile-search-timeout-seconds must be a positive integer");
        }
        YamlConfiguration language = read(directory.resolve("messages.yml"));
        Map<String, String> messages = new HashMap<>();
        for (String key : REQUIRED) messages.put(key, string(language, key, "messages.yml"));
        // Existing 0.1 installations need not overwrite their customized language files.
        try (var resource = DeskSettings.class.getResourceAsStream("/messages.yml")) {
            if (resource == null) throw new IOException("Missing bundled messages.yml");
            var defaults = new YamlConfiguration();
            defaults.loadFromString(new String(resource.readAllBytes(), StandardCharsets.UTF_8));
            for (String key : defaults.getKeys(false)) {
                if (!messages.containsKey(key)) messages.put(key, language.contains(key)
                        ? string(language, key, "messages.yml") : string(defaults, key, "bundled messages.yml"));
            }
        }
        return new DeskSettings(prefix, messages, seconds, searchSeconds);
    }

    public String message(String key) {
        return prefix + messages.get(key);
    }

    private static YamlConfiguration read(Path path) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(path, StandardCharsets.UTF_8));
        return yaml;
    }

    private static String string(YamlConfiguration yaml, String key, String file) throws InvalidConfigurationException {
        if (!(yaml.get(key) instanceof String value)) {
            throw new InvalidConfigurationException(file + ": expected text at '" + key + "'");
        }
        return value;
    }
}
