package dev.xzudev.staffdesk.report;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MultiplayerReportingTest {
    @Test void independentReportersCanReportTheSamePlayer(@TempDir Path directory) throws Exception {
        Clock clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
        var store = new ReportStore(directory, clock);
        UUID alice = UUID.randomUUID(), bob = UUID.randomUUID(), target = UUID.randomUUID();
        var first = store.create(alice, "Alice", target, "Target", "first incident", 60);
        var second = store.create(bob, "Bob", target, "Target", "second incident", 60);
        store.close(first.id());
        var reopened = new ReportStore(directory, clock);
        assertFalse(reopened.find(second.id()).orElseThrow().closed());
        assertEquals(ReportStore.Rejection.DUPLICATE, assertThrows(ReportStore.Rejected.class,
                () -> reopened.create(bob, "Renamed", target, "NewName", "again", 0)).reason());
        assertEquals(ReportStore.Rejection.COOLDOWN, assertThrows(ReportStore.Rejected.class,
                () -> reopened.create(alice, "Alice", bob, "Bob", "another incident", 60)).reason());
    }
}
