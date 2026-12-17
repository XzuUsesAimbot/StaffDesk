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
        assertEquals(30, updated.searchTimeoutSeconds());
    }

    @Test
    void searchTimeoutMustBeAPositiveInteger() throws Exception {
        copyDefault("messages.yml");
        String config = "message-prefix: ''\nprofile-search-timeout-seconds: ";
        Path path = directory.resolve("config.yml");
        Files.writeString(path, config + "7\n");
        assertEquals(7, DeskSettings.load(directory).searchTimeoutSeconds());
        for (String invalid : new String[]{"0", "-1", "soon", "1.5"}) {
            Files.writeString(path, config + invalid + "\n");
            assertThrows(InvalidConfigurationException.class, () -> DeskSettings.load(directory));
        }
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
