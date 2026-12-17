package dev.xzudev.staffdesk.profile;

import dev.xzudev.staffdesk.report.PlayerReport.Moderator;
import dev.xzudev.staffdesk.report.ReportStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PlayerProfileTest {
    @TempDir Path directory;
    final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    final UUID player = UUID.randomUUID(), other = UUID.randomUUID();
    final Moderator mod = new Moderator(UUID.randomUUID(), "Mod");

    @Test void historyUsesUuidNotHistoricalName() throws Exception {
        var reports = new ReportStore(directory, clock);
        var by = reports.create(player, "OldName", other, "Other", "spam", 0);
        var incoming = reports.create(other, "Other", player, "NewName", "damage", 0);
        var closed = reports.close(incoming.id(), mod.id());
        reports.create(other, "Other", mod.id(), "Mod", "unrelated", 0);
        var profile = PlayerHistory.from(player, reports.newestFirst());
        assertEquals(List.of(by), profile.submitted());
        assertEquals(List.of(closed), profile.against());
        assertEquals(1, profile.open());
        assertEquals(1, profile.closed());
        assertEquals(2, profile.total());
    }

    @Test void notesPersistIndependentlyOfReportNotes() throws Exception {
        var reports = new ReportStore(directory, clock);
        var r = reports.create(other, "Other", player, "Player", "spam", 0);
        reports.note(r.id(), mod.id(), "Report only");
        Path file = directory.resolve("reports.dat");
        byte[] before = Files.readAllBytes(file);
        var notes = new PlayerNoteStore(directory, clock);
        var first = notes.add(player, mod, "First observation");
        var second = notes.add(player, mod, "Second observation");
        notes.add(other, mod, "Different profile");
        assertThrows(IllegalArgumentException.class, () -> notes.add(player, mod, "  "));
        var saved = new PlayerNoteStore(directory, clock).newestFirst(player);
        assertEquals(List.of(second, first), saved);
        assertEquals(mod, saved.getFirst().author());
        assertEquals(clock.instant(), saved.getFirst().at());
        assertArrayEquals(before, Files.readAllBytes(file));
    }
}
