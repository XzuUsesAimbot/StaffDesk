package dev.xzudev.staffdesk.command;

import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ProfileAccessTest {
    // Denied requests must return before resolving the target or submitting a write.
    private final ProfileCommand command = new ProfileCommand(null, null, null, null, null, null);

    private CommandSender sender(Set<String> grants, List<String> messages) {
        return (CommandSender) Proxy.newProxyInstance(CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "hasPermission" -> grants.contains(args[0]);
                    case "sendMessage" -> { messages.add((String) args[0]); yield null; }
                    default -> throw new AssertionError(method.toString());
                });
    }

    private void denied(Set<String> grants, String... args) {
        var messages = new ArrayList<String>();
        assertTrue(command.onCommand(sender(grants, messages), null, "staffprofile", args));
        assertEquals(List.of("No permission."), messages);
    }

    @Test void readingNotesRequiresBothProfileAndView() {
        denied(Set.of(ProfileCommand.VIEW), "Alex", "notes");
        denied(Set.of(ProfileCommand.PROFILE, ProfileCommand.ADD, "staffdesk.reports"), "Alex", "notes");
    }

    @Test void viewingNotesDoesNotGrantWriteOrHistoryAccess() {
        var grants = Set.of(ProfileCommand.PROFILE, ProfileCommand.VIEW);
        denied(grants, "Alex", "addnote", "test");
        denied(grants, "Alex");
        assertEquals(List.of("notes"), command.onTabComplete(sender(grants, new ArrayList<>()), null,
                "staffprofile", new String[]{"Alex", ""}));
    }
}
