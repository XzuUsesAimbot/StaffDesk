package dev.xzudev.staffdesk.storage;

import java.io.*;
import java.nio.file.*;

/** Per snapshot: 16 MiB and 50,000 top-level records; per report: 10,000 history events. */
public final class SnapshotLimits {
    private SnapshotLimits() {}
    public static final int RECORDS = 50_000, EVENTS = 10_000, BYTES = 16 * 1024 * 1024;

    public static int count(int value, int limit) throws IOException {
        if (value < 0 || value > limit) throw new IOException("Record count " + value + " outside 0.." + limit);
        return value;
    }

    public static void checkSize(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) > BYTES)
            throw new IOException("Expected a regular snapshot of at most " + BYTES + " bytes");
    }

    public static DataInputStream open(Path file) throws IOException {
        checkSize(file);
        try (var stream = Files.newInputStream(file)) {
            byte[] data = stream.readNBytes(BYTES + 1);
            if (data.length > BYTES) throw new IOException("Snapshot grew beyond size limit");
            return new DataInputStream(new ByteArrayInputStream(data));
        }
    }

    public static IOException loadFailure(Path file, Exception cause) {
        return new IOException("Cannot load " + file + ". No data was saved. Stop the server, back up this file, restore a known-good snapshot within the limits, then restart.", cause);
    }
}
