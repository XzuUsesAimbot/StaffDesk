package dev.xzudev.staffdesk.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class DeskSettingsTest {
    @TempDir Path directory;

    private void copyDefault(String name) throws Exception {
        try (InputStream resource = DeskSettingsTest.class.getResourceAsStream("/" + name)) {
            assertNotNull(resource, name);
            Files.copy(resource, directory.resolve(name));
        }
    }

    @Test
    void bundledSettingsLoadAndAcceptACustomPrefix() throws Exception {
        copyDefault("config.yml");
        copyDefault("messages.yml");
        DeskSettings original = DeskSettings.load(directory);
        Files.writeString(directory.resolve("config.yml"), "message-prefix: '[Desk] '\n");
        DeskSettings updated = DeskSettings.load(directory);
        assertEquals("[Desk] " + original.messages().get("version"), updated.message("version"));
    }

    @Test
    void incompleteMessageFileIsRejected() throws Exception {
        copyDefault("config.yml");
        Files.writeString(directory.resolve("messages.yml"), "help-header: Help\n");
        assertThrows(InvalidConfigurationException.class, () -> DeskSettings.load(directory));
    }

    @Test
    void nonTextPrefixIsRejected() throws Exception {
        Files.writeString(directory.resolve("config.yml"), "message-prefix: 42\n");
        copyDefault("messages.yml");
        assertThrows(InvalidConfigurationException.class, () -> DeskSettings.load(directory));
    }
}
