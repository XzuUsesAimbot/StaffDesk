package dev.xzudev.staffdesk.report;

import java.io.*;
import java.nio.file.*;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/** Local snapshot store. Mutations become visible only after atomic replacement succeeds. */
public final class ReportStore {
    private static final int FORMAT = 0x53445231; // SDR1
    private final Path file;
    private final Clock clock;
    private final NavigableMap<Long, PlayerReport> reports = new TreeMap<>();

    public ReportStore(Path directory, Clock clock) throws IOException {
        Files.createDirectories(directory);
        this.clock = Objects.requireNonNull(clock);
        file = directory.resolve("reports.dat");
        if (Files.notExists(file)) return;
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != FORMAT) throw new IOException("Unknown reports.dat format");
            int count = in.readInt();
            if (count < 0) throw new IOException("Invalid report count");
            for (int i = 0; i < count; i++) {
                var report = new PlayerReport(in.readLong(), uuid(in), in.readUTF(), uuid(in), in.readUTF(),
                        in.readUTF(), Instant.ofEpochMilli(in.readLong()), status(in));
                if (reports.putIfAbsent(report.id(), report) != null) throw new IOException("Duplicate report ID");
            }
            if (in.read() != -1) throw new IOException("Trailing report data");
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid report record", ex);
        }
    }

    private static boolean status(DataInputStream in) throws IOException {
        return switch (in.readUnsignedByte()) {
            case 0 -> false;
            case 1 -> true;
            default -> throw new IOException("Invalid report status");
        };
    }

    private static UUID uuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }

    private static void uuid(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }

    public enum Rejection { SELF, DUPLICATE, COOLDOWN, INVALID, NOT_FOUND, ALREADY_CLOSED }

    public static final class Rejected extends Exception {
        private final Rejection reason;
        Rejected(Rejection reason) { super(reason.name()); this.reason = reason; }
        public Rejection reason() { return reason; }
    }

    public synchronized PlayerReport create(UUID reporter, String name, UUID target, String targetName,
                                            String reason, long cooldownSeconds) throws Rejected, IOException {
        if (reporter.equals(target)) throw new Rejected(Rejection.SELF);
        Instant now = Instant.ofEpochMilli(clock.millis());
        boolean cooling = false;
        for (var previous : reports.values()) {
            if (!previous.reporterId().equals(reporter)) continue;
            if (!previous.closed() && previous.targetId().equals(target)) throw new Rejected(Rejection.DUPLICATE);
            if (cooldownSeconds > 0 && Duration.between(previous.createdAt(), now).getSeconds() < cooldownSeconds) cooling = true;
        }
        if (cooling) throw new Rejected(Rejection.COOLDOWN);
        long last = reports.isEmpty() ? 0 : reports.lastKey();
        if (last == Long.MAX_VALUE) throw new IOException("Report ID space exhausted");
        PlayerReport report;
        try {
            report = new PlayerReport(last + 1, reporter, name, target, targetName, reason, now, false);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new Rejected(Rejection.INVALID);
        }
        return commit(report);
    }

    public synchronized Optional<PlayerReport> find(long id) { return Optional.ofNullable(reports.get(id)); }
    public synchronized List<PlayerReport> newestFirst() { return List.copyOf(reports.descendingMap().values()); }

    public synchronized PlayerReport close(long id) throws IOException, Rejected {
        var report = reports.get(id);
        if (report == null) throw new Rejected(Rejection.NOT_FOUND);
        if (report.closed()) throw new Rejected(Rejection.ALREADY_CLOSED);
        return commit(report.asClosed());
    }

    private PlayerReport commit(PlayerReport change) throws IOException {
        Path tmp = Files.createTempFile(file.getParent(), "reports-", ".tmp");
        try {
            try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
                boolean append = !reports.containsKey(change.id());
                out.writeInt(FORMAT);
                out.writeInt(Math.addExact(reports.size(), append ? 1 : 0));
                for (var report : reports.values()) write(out, report.id() == change.id() ? change : report);
                if (append) write(out, change);
            }
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            reports.put(change.id(), change);
            return change;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void write(DataOutputStream out, PlayerReport report) throws IOException {
        out.writeLong(report.id());
        uuid(out, report.reporterId()); out.writeUTF(report.reporterName());
        uuid(out, report.targetId()); out.writeUTF(report.targetName());
        out.writeUTF(report.reason()); out.writeLong(report.createdAt().toEpochMilli()); out.writeBoolean(report.closed());
    }
}
