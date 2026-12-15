package dev.xzudev.staffdesk.command;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DeskActionTest {
    @Test
    void noArgumentsSelectHelp() {
        assertEquals(Optional.of(DeskAction.HELP), DeskAction.parse(new String[0]));
    }

    @Test
    void acceptsKnownActionsWithoutCaseSensitivity() {
        assertEquals(Optional.of(DeskAction.VERSION), DeskAction.parse(new String[]{"VeRsIoN"}));
        assertEquals(Optional.of(DeskAction.RELOAD), DeskAction.parse(new String[]{"reload"}));
    }

    @Test
    void rejectsUnknownActionsAndUnexpectedArguments() {
        assertTrue(DeskAction.parse(new String[]{"delete"}).isEmpty());
        assertTrue(DeskAction.parse(new String[]{"reload", "all"}).isEmpty());
    }

    @Test
    void completionRequiresBothPermissionAndMatchingPrefix() {
        Set<String> permissions = Set.of("staffdesk.help", "staffdesk.version");
        assertEquals(List.of("help", "version"), DeskAction.visible("", permissions::contains));
        assertEquals(List.of("version"), DeskAction.visible("VE", permissions::contains));
        assertTrue(DeskAction.visible("re", permissions::contains).isEmpty());
        assertEquals(List.of("reload"), DeskAction.visible("re", "staffdesk.reload"::equals));
    }
}
