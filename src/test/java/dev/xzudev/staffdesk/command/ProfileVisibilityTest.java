package dev.xzudev.staffdesk.command;

import net.kyori.adventure.text.TextComponent;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProfileVisibilityTest {
    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static Player target(String name) {
        return stub(Player.class, (self, method, args) -> switch (method.getName()) {
            case "getName" -> name;
            case "getPlayer" -> self;
            case "isOnline" -> true;
            default -> throw new AssertionError(method);
        });
    }

    @Test void statusAndCompletionsRespectTheViewersVisibility() {
        Player hidden = target("Hidden"), shown = target("Shown");
        Player viewer = stub(Player.class, (self, method, args) -> switch (method.getName()) {
            case "hasPermission" -> ProfileCommand.PROFILE.equals(args[0]);
            case "canSee" -> args[0] == shown;
            default -> throw new AssertionError(method);
        });
        Server server = stub(Server.class, (self, method, args) -> {
            if (method.getName().equals("getOnlinePlayers")) return List.of(hidden, shown);
            throw new AssertionError(method);
        });
        var command = new ProfileCommand(server, null, null, null, null, null);
        assertEquals(List.of("Shown"), command.onTabComplete(viewer, null, "staffprofile", new String[]{""}));
        assertEquals("Offline", status(viewer, hidden));
        assertEquals("Online", status(viewer, shown));
    }

    private static String status(Player viewer, Player target) {
        return ((TextComponent) ProfileCommand.profileStatus(viewer, target).children().getFirst()).content();
    }
}
