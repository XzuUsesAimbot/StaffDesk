package dev.xzudev.staffdesk.report;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
        store.close(first.id(), UUID.randomUUID());
        var reopened = new ReportStore(directory, clock);
        assertFalse(reopened.find(second.id()).orElseThrow().closed());
        assertEquals(ReportStore.Rejection.DUPLICATE, assertThrows(ReportStore.Rejected.class,
                () -> reopened.create(bob, "Renamed", target, "NewName", "again", 0)).reason());
        assertEquals(ReportStore.Rejection.COOLDOWN, assertThrows(ReportStore.Rejected.class,
                () -> reopened.create(alice, "Alice", bob, "Bob", "another incident", 60)).reason());
    }

    @Test void competingClaimsHaveOneDurableWinner(@TempDir Path directory) throws Exception {
        var store = new ReportStore(directory, Clock.systemUTC());
        long id = store.create(UUID.randomUUID(), "Reporter", UUID.randomUUID(), "Target", "incident", 0).id();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<PlayerReport.Moderator> claim = () -> {
            var mod = new PlayerReport.Moderator(UUID.randomUUID(), "Moderator");
            ready.countDown();
            assertTrue(start.await(10, TimeUnit.SECONDS));
            try { return store.claim(id, mod).assignee(); }
            catch (ReportStore.Rejected ex) { assertEquals(ReportStore.Rejection.ALREADY_ASSIGNED, ex.reason()); return null; }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(claim); var second = pool.submit(claim);
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            var a = first.get(10, TimeUnit.SECONDS); var b = second.get(10, TimeUnit.SECONDS);
            assertNotEquals(a == null, b == null);
            var saved = new ReportStore(directory, Clock.systemUTC()).find(id).orElseThrow();
            assertEquals(a != null ? a : b, saved.assignee());
            assertEquals(1, saved.history().size());
            assertEquals(saved.assignee().id(), saved.history().getFirst().staffId());
        }
    }
}
