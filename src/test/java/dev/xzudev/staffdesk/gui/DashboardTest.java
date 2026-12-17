package dev.xzudev.staffdesk.gui;

import dev.xzudev.staffdesk.report.PlayerReport;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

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

    @Test
    void reportCardsShowManagementStateIncludingLegacyDefaults() {
        var reporter = UUID.randomUUID();
        var target = UUID.randomUUID();
        var legacy = new PlayerReport(1, reporter, "Reporter", target, "Target", "Reason", Instant.EPOCH, false);
        assertEquals(List.of("Status: Open", "Assigned: Unassigned", "Priority: NORMAL"), Dashboard.summary(legacy));
        var closed = new PlayerReport(1, reporter, "Reporter", target, "Target", "Reason", Instant.EPOCH, true,
                new PlayerReport.Moderator(UUID.randomUUID(), "Alex"), PlayerReport.Priority.URGENT, List.of());
        assertEquals(List.of("Status: Closed", "Assigned: Alex", "Priority: URGENT"), Dashboard.summary(closed));
    }
}
