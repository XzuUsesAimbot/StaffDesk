package dev.xzudev.staffdesk.storage;

import dev.xzudev.staffdesk.profile.PlayerNoteStore;
import dev.xzudev.staffdesk.report.ReportStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.time.Clock;
import static org.junit.jupiter.api.Assertions.*;

class SnapshotLoadingTest {
    @TempDir Path directory;

    enum Store {
        REPORT("reports.dat", 0x53445232), NOTE("player-notes.dat", 0x53444E31);
        final String file;
        final int format;
        Store(String file, int format) { this.file = file; this.format = format; }
        void load(Path directory) throws IOException {
            if (this == REPORT) new ReportStore(directory, Clock.systemUTC());
            else new PlayerNoteStore(directory, Clock.systemUTC());
        }
    }

    @Test void sizeIsRejectedBeforeParsing() throws Exception {
        for (var store : Store.values()) {
            Path file = directory.resolve(store.file);
            long size = SnapshotLimits.BYTES + 1L;
            try (var out = new RandomAccessFile(file.toFile(), "rw")) { out.setLength(size); }
            var failure = assertThrows(IOException.class, () -> store.load(directory));
            assertTrue(failure.getCause().getMessage().contains("bytes"));
            assertTrue(failure.getMessage().contains(store.file));
            assertTrue(failure.getMessage().contains("restore"));
            assertEquals(size, Files.size(file));
        }
    }

    @Test void rejectsInvalidCountsBeforeReadingRecords() throws Exception {
        for (var store : Store.values()) {
            for (int count : new int[]{-1, SnapshotLimits.RECORDS + 1}) {
                byte[] header = ByteBuffer.allocate(8).putInt(store.format).putInt(count).array();
                Path file = Files.write(directory.resolve(store.file), header);
                var failure = assertThrows(IOException.class, () -> store.load(directory));
                assertTrue(failure.getCause().getMessage().contains("Record count"));
                assertArrayEquals(header, Files.readAllBytes(file));
            }
        }
    }

    @Test void trailingBytesAreNotSilentlyDiscarded() throws Exception {
        for (var store : Store.values()) {
            byte[] snapshot = ByteBuffer.allocate(9).putInt(store.format).putInt(0).put((byte) 1).array();
            Path file = Files.write(directory.resolve(store.file), snapshot);
            assertThrows(IOException.class, () -> store.load(directory));
            assertArrayEquals(snapshot, Files.readAllBytes(file));
        }
    }
}
