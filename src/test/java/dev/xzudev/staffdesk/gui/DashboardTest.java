package dev.xzudev.staffdesk.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DashboardTest {
    @Test
    void dashboardInventoryTitleIsBoldDarkRed() {
        String title = "StaffDesk | Dashboard";
        assertEquals(Component.text(title).color(NamedTextColor.DARK_RED).decorate(TextDecoration.BOLD),
                Dashboard.dashboardTitle(title));
    }

    @Test
    void emptyMenuStillHasAFirstPage() {
        assertEquals(0, Dashboard.lastPage(0));
    }

    @Test
    void footerSlotsNeverCountTowardsPageCapacity() {
        assertEquals(0, Dashboard.lastPage(45));
        assertEquals(1, Dashboard.lastPage(46));
        assertEquals(1, Dashboard.lastPage(90));
        assertEquals(2, Dashboard.lastPage(91));
    }
}
