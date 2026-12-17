package dev.xzudev.staffdesk.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProfilePageTest {
    @Test void eachSectionSlicesRowsAndLinksOnlyToAdjacentPages() {
        var id = UUID.randomUUID();
        var messages = new ArrayList<Component>();
        var sender = (CommandSender) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{CommandSender.class}, (p,m,a) -> {
            if (!m.getName().equals("sendMessage")) throw new AssertionError(m);
            messages.add((Component)a[0]); return null;
        });
        for (String section : List.of("history", "notes")) {
            String base = "/staffdesk:staffprofile " + id + " " + section + " ";
            for (int page = 1; page <= 3; page++) {
                messages.clear();
                ProfileCommand.showPage(sender, id, section, page, 17, i -> Component.text("row " + i));
                Component nav = messages.remove(messages.size() - 1);
                int first = (page - 1) * 8;
                assertEquals(Math.min(8, 17 - first), messages.size());
                for (int i = 0; i < messages.size(); i++) assertEquals(Component.text("row " + (first + i)), messages.get(i));
                var expected = new ArrayList<ClickEvent>();
                if (page > 1) expected.add(ClickEvent.runCommand(base + (page - 1)));
                if (page < 3) expected.add(ClickEvent.runCommand(base + (page + 1)));
                assertEquals(expected, nav.children().stream().map(c -> c.clickEvent()).filter(Objects::nonNull).toList());
            }
        }
    }
}
