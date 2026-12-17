package dev.xzudev.staffdesk.report;

import java.io.IOException;
import java.nio.file.*;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ReportWriterTest {
    private static PlayerReport create(ReportStore store) throws Exception {
        return store.create(UUID.randomUUID(), "Reporter", UUID.randomUUID(), "Target", "incident", 0);
    }

    @Test void closeDrainsQueuedTransactionsInOrder(@TempDir Path dir) throws Exception {
        var store = new ReportStore(dir, Clock.systemUTC());
        var release = new CountDownLatch(1);
        var caller = Thread.currentThread();
        var writer = new ReportWriter();
        CompletableFuture<PlayerReport> first, second;
        try (writer) {
            first = writer.submit(() -> {
                if (Thread.currentThread() == caller || !release.await(5, TimeUnit.SECONDS))
                    throw new IllegalStateException("Expected background transaction");
                return create(store);
            });
            second = writer.submit(() -> create(store));
            assertFalse(second.isDone());
            assertTrue(store.newestFirst().isEmpty());
            release.countDown();
        }
        assertTrue(first.isDone() && second.isDone());
        assertEquals(1, first.join().id());
        assertEquals(2, second.join().id());
        assertEquals(store.newestFirst(), new ReportStore(dir, Clock.systemUTC()).newestFirst());
        assertTrue(writer.submit(() -> create(store)).isCompletedExceptionally());
    }

    @Test void failedReplacementDoesNotPublishOrConsumeId(@TempDir Path dir) throws Exception {
        var store = new ReportStore(dir, Clock.systemUTC());
        var destination = Files.createDirectory(dir.resolve("reports.dat"));
        try (var writer = new ReportWriter()) {
            var failure = assertThrows(ExecutionException.class,
                    () -> writer.submit(() -> create(store)).get(5, TimeUnit.SECONDS));
            assertInstanceOf(IOException.class, failure.getCause());
            assertTrue(store.newestFirst().isEmpty());
            Files.delete(destination);
            assertEquals(1, writer.submit(() -> create(store)).get(5, TimeUnit.SECONDS).id());
            assertEquals(store.newestFirst(), new ReportStore(dir, Clock.systemUTC()).newestFirst());
        }
    }
}
