package dev.xzudev.staffdesk.report;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import java.util.UUID;
import dev.xzudev.staffdesk.report.PlayerReport.*;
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
        assertTrue(reopened.close(1, other).closed());
        assertEquals(ReportStore.Rejection.ALREADY_CLOSED, assertThrows(ReportStore.Rejected.class, () -> reopened.close(1, other)).reason());
        assertEquals(ReportStore.Rejection.COOLDOWN, assertThrows(ReportStore.Rejected.class,
                () -> reopened.create(alice, "Alice", other, "Other", "spam", 60)).reason());
        var later = new ReportStore(directory, Clock.offset(clock, Duration.ofSeconds(60)));
        assertTrue(later.find(1).orElseThrow().closed());
        var second = later.create(alice, "Alice", bob, "NewName", "new incident", 60);
        assertEquals(2L, second.id());
        assertEquals(second, later.newestFirst().getFirst());
    }

    @Test void migratesLegacyAndPersistsOnlySuccessfulStaffActions() throws Exception {
        Path file = directory.resolve("reports.dat");
        try (var out = new DataOutputStream(Files.newOutputStream(file))) {
            out.writeInt(0x53445231); out.writeInt(1); out.writeLong(7);
            out.writeLong(alice.getMostSignificantBits()); out.writeLong(alice.getLeastSignificantBits()); out.writeUTF("Alice");
            out.writeLong(bob.getMostSignificantBits()); out.writeLong(bob.getLeastSignificantBits()); out.writeUTF("Bob");
            out.writeUTF("spawn damage"); out.writeLong(clock.millis()); out.writeBoolean(false);
        }
        var store = new ReportStore(directory, clock);
        var legacy = store.find(7).orElseThrow();
        assertEquals(Priority.NORMAL, legacy.priority()); assertNull(legacy.assignee()); assertTrue(legacy.history().isEmpty());
        var mod = new Moderator(other, "Mod");
        var backup = new Moderator(UUID.randomUUID(), "Backup");
        store.claim(7, mod);
        assertEquals(ReportStore.Rejection.ALREADY_ASSIGNED, assertThrows(ReportStore.Rejected.class, () -> store.claim(7, backup)).reason());
        assertEquals(ReportStore.Rejection.NOT_OWNER, assertThrows(ReportStore.Rejected.class, () -> store.unclaim(7, backup.id())).reason());
        store.unclaim(7, other);
        store.assign(7, other, mod);
        store.assign(7, other, backup);
        store.priority(7, other, Priority.URGENT);
        store.note(7, backup.id(), "Checked spawn logs");
        var closed = store.close(7, backup.id());
        var saved = new ReportStore(directory, clock).find(7).orElseThrow();
        assertEquals(closed, saved); assertEquals(backup, saved.assignee()); assertEquals(Priority.URGENT, saved.priority());
        assertEquals(List.of(Action.CLAIM, Action.UNCLAIM, Action.ASSIGN, Action.REASSIGN, Action.PRIORITY, Action.NOTE, Action.RESOLVE), saved.history().stream().map(Event::action).toList());
        assertEquals(List.of(other, other, other, other, other, backup.id(), backup.id()), saved.history().stream().map(Event::staffId).toList());
        assertTrue(saved.history().stream().allMatch(e -> clock.instant().equals(e.at())));
        assertEquals("Checked spawn logs", saved.history().get(5).detail());
    }

    @Test void rejectsInvalidInputsWithoutConsumingIds() throws Exception {
        var store = new ReportStore(directory, clock);
        assertEquals(ReportStore.Rejection.SELF, assertThrows(ReportStore.Rejected.class,
                () -> store.create(alice, "Alice", alice, "Alias", "test", 0)).reason());
        for (String invalid : new String[]{"  ", "x".repeat(257), "two\nlines"}) {
            assertEquals(ReportStore.Rejection.INVALID, assertThrows(ReportStore.Rejected.class,
                    () -> store.create(alice, "Alice", bob, "Bob", invalid, 0)).reason());
        }
        assertEquals(ReportStore.Rejection.NOT_FOUND, assertThrows(ReportStore.Rejected.class, () -> store.close(1, other)).reason());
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
