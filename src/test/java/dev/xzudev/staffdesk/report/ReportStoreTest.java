package dev.xzudev.staffdesk.report;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ReportStoreTest {
    @TempDir Path directory;
    final Clock clock = Clock.fixed(Instant.parse("2026-01-01T12:00:00Z"), ZoneOffset.UTC);
    final UUID alice = UUID.randomUUID(), bob = UUID.randomUUID(), other = UUID.randomUUID();

    @Test void lifecycleSurvivesRestart() throws Exception {
        var store = new ReportStore(directory, clock);
        var first = store.create(alice, "Alice", bob, "Bob", "  griefing spawn  ", 60);
        assertEquals(1L, first.id());
        assertEquals("griefing spawn", first.reason());
        assertEquals(clock.instant(), first.createdAt());
        assertFalse(first.closed());
        var reopened = new ReportStore(directory, clock);
        assertEquals(first, reopened.find(1).orElseThrow());
        assertEquals(ReportStore.Rejection.DUPLICATE, assertThrows(ReportStore.Rejected.class,
                () -> reopened.create(alice, "Alias", bob, "Bob", "again", 0)).reason());
        assertTrue(reopened.close(1).closed());
        assertEquals(ReportStore.Rejection.ALREADY_CLOSED, assertThrows(ReportStore.Rejected.class, () -> reopened.close(1)).reason());
        assertEquals(ReportStore.Rejection.COOLDOWN, assertThrows(ReportStore.Rejected.class,
                () -> reopened.create(alice, "Alice", other, "Other", "spam", 60)).reason());
        var later = new ReportStore(directory, Clock.offset(clock, Duration.ofSeconds(60)));
        assertTrue(later.find(1).orElseThrow().closed());
        var second = later.create(alice, "Alice", bob, "NewName", "new incident", 60);
        assertEquals(2L, second.id());
        assertEquals(second, later.newestFirst().getFirst());
    }

    @Test void rejectsInvalidInputsWithoutConsumingIds() throws Exception {
        var store = new ReportStore(directory, clock);
        assertEquals(ReportStore.Rejection.SELF, assertThrows(ReportStore.Rejected.class,
                () -> store.create(alice, "Alice", alice, "Alias", "test", 0)).reason());
        for (String invalid : new String[]{"  ", "x".repeat(257), "two\nlines"}) {
            assertEquals(ReportStore.Rejection.INVALID, assertThrows(ReportStore.Rejected.class,
                    () -> store.create(alice, "Alice", bob, "Bob", invalid, 0)).reason());
        }
        assertEquals(ReportStore.Rejection.NOT_FOUND, assertThrows(ReportStore.Rejected.class, () -> store.close(1)).reason());
        assertEquals(1L, store.create(alice, "Alice", bob, "Bob", "test", 0).id());
    }

    @Test void corruptFileIsNotOverwritten() throws Exception {
        Path file = directory.resolve("reports.dat");
        byte[] corrupt = {0, 1, 2};
        Files.write(file, corrupt);
        assertThrows(IOException.class, () -> new ReportStore(directory, clock));
        assertArrayEquals(corrupt, Files.readAllBytes(file));
    }
}
