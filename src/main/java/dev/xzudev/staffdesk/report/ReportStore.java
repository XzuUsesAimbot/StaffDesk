package dev.xzudev.staffdesk.report;

import java.io.*;
import java.nio.file.*;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import dev.xzudev.staffdesk.report.PlayerReport.*;
import dev.xzudev.staffdesk.storage.SnapshotLimits;

/** Serialized mutations publish a new read-only snapshot only after atomic replacement. */
public final class ReportStore {
    private static final int LEGACY = 0x53445231, FORMAT = 0x53445232;
    private final Path file;
    private final Clock clock;
    // Maps are never modified after publication. Readers need not wait for disk I/O.
    private volatile NavigableMap<Long, PlayerReport> reports = Collections.emptyNavigableMap();

    public ReportStore(Path directory, Clock clock) throws IOException {
        Files.createDirectories(directory);
        this.clock = Objects.requireNonNull(clock);
        file = directory.resolve("reports.dat");
        if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) return;
        try (var in = SnapshotLimits.open(file)) {
            int format = in.readInt();
            if (format != FORMAT && format != LEGACY) throw new IOException("Unknown reports.dat format");
            int count = SnapshotLimits.count(in.readInt(), SnapshotLimits.RECORDS);
            var loaded = new TreeMap<Long, PlayerReport>();
            for (int i = 0; i < count; i++) {
                var report = read(in, format);
                if (loaded.putIfAbsent(report.id(), report) != null) throw new IOException("Duplicate report ID");
            }
            if (in.read() != -1) throw new IOException("Trailing report data");
            reports = loaded;
        } catch (IOException | IllegalArgumentException ex) {
            throw SnapshotLimits.loadFailure(file, ex);
        }
    }

    private static PlayerReport read(DataInputStream in, int format) throws IOException {
        long id = in.readLong();
        UUID reporter = uuid(in); String name = in.readUTF();
        UUID target = uuid(in); String targetName = in.readUTF();
        String reason = in.readUTF(); Instant created = instant(in); boolean closed = flag(in);
        if (format == LEGACY) return new PlayerReport(id, reporter, name, target, targetName, reason, created, closed);
        Moderator owner = flag(in) ? new Moderator(uuid(in), in.readUTF()) : null;
        Priority level = Priority.valueOf(in.readUTF());
        List<Event> events = new ArrayList<>();
        for (int remaining = SnapshotLimits.count(in.readInt(), SnapshotLimits.EVENTS); remaining > 0; remaining--) {
            events.add(new Event(instant(in), uuid(in), Action.valueOf(in.readUTF()), in.readUTF()));
        }
        return new PlayerReport(id, reporter, name, target, targetName, reason, created, closed, owner, level, events);
    }

    private static Instant instant(DataInputStream in) throws IOException { return Instant.ofEpochMilli(in.readLong()); }
    private static boolean flag(DataInputStream in) throws IOException {
        return switch (in.readUnsignedByte()) {
            case 0 -> false;
            case 1 -> true;
            default -> throw new IOException("Invalid flag");
        };
    }
    private static UUID uuid(DataInputStream in) throws IOException { return new UUID(in.readLong(), in.readLong()); }
    private static void uuid(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits()); out.writeLong(id.getLeastSignificantBits());
    }

    public enum Rejection { SELF, DUPLICATE, COOLDOWN, INVALID, NOT_FOUND, ALREADY_CLOSED, ALREADY_ASSIGNED, NOT_OWNER, UNCHANGED }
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

    public Optional<PlayerReport> find(long id) { return Optional.ofNullable(reports.get(id)); }
    public List<PlayerReport> newestFirst() { return List.copyOf(reports.descendingMap().values()); }

    private PlayerReport open(long id) throws Rejected {
        var r = reports.get(id);
        if (r == null) throw new Rejected(Rejection.NOT_FOUND);
        if (r.closed()) throw new Rejected(Rejection.ALREADY_CLOSED);
        return r;
    }
    private Event event(UUID actor, Action action, String detail) {
        return new Event(Instant.ofEpochMilli(clock.millis()), actor, action, detail);
    }
    private static String describe(Moderator m) { return m.name() + " (" + m.id() + ")"; }

    public synchronized PlayerReport claim(long id, Moderator actor) throws IOException, Rejected {
        var r = open(id);
        if (r.assignee() != null) throw new Rejected(Rejection.ALREADY_ASSIGNED);
        return commit(r.updated(actor, r.priority(), false, event(actor.id(), Action.CLAIM, describe(actor))));
    }
    public synchronized PlayerReport unclaim(long id, UUID actor) throws IOException, Rejected {
        var r = open(id);
        if (r.assignee() == null || !r.assignee().id().equals(actor)) throw new Rejected(Rejection.NOT_OWNER);
        return commit(r.updated(null, r.priority(), false, event(actor, Action.UNCLAIM, describe(r.assignee()))));
    }
    public synchronized PlayerReport assign(long id, UUID actor, Moderator target) throws IOException, Rejected {
        var r = open(id);
        var old = r.assignee();
        if (old != null && old.id().equals(target.id())) throw new Rejected(Rejection.UNCHANGED);
        var change = old == null ? event(actor, Action.ASSIGN, describe(target))
                : event(actor, Action.REASSIGN, describe(old) + " -> " + describe(target));
        return commit(r.updated(target, r.priority(), false, change));
    }
    public synchronized PlayerReport priority(long id, UUID actor, Priority level) throws IOException, Rejected {
        var r = open(id);
        if (level == r.priority()) throw new Rejected(Rejection.UNCHANGED);
        return commit(r.updated(r.assignee(), level, false, event(actor, Action.PRIORITY, r.priority() + " -> " + level)));
    }
    public synchronized PlayerReport note(long id, UUID actor, String text) throws IOException, Rejected {
        var r = open(id);
        Event note;
        try { note = event(actor, Action.NOTE, text); }
        catch (IllegalArgumentException | NullPointerException ex) { throw new Rejected(Rejection.INVALID); }
        return commit(r.updated(r.assignee(), r.priority(), false, note));
    }
    public synchronized PlayerReport close(long id, UUID actor) throws IOException, Rejected {
        var r = open(id);
        return commit(r.updated(r.assignee(), r.priority(), true, event(actor, Action.RESOLVE, "Resolved")));
    }

    private PlayerReport commit(PlayerReport change) throws IOException {
        int count = SnapshotLimits.count(reports.size() + (reports.containsKey(change.id()) ? 0 : 1), SnapshotLimits.RECORDS);
        SnapshotLimits.count(change.history().size(), SnapshotLimits.EVENTS);
        var next = new TreeMap<>(reports);
        next.put(change.id(), change);
        Path tmp = Files.createTempFile(file.getParent(), "reports-", ".tmp");
        try {
            try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
                out.writeInt(FORMAT);
                out.writeInt(count);
                for (var report : next.values()) write(out, report);
            }
            SnapshotLimits.checkSize(tmp);
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException ex) {
            try { Files.deleteIfExists(tmp); } catch (IOException cleanup) { ex.addSuppressed(cleanup); }
            throw ex;
        }
        reports = next;
        return change;
    }

    private static void write(DataOutputStream out, PlayerReport r) throws IOException {
        out.writeLong(r.id()); uuid(out, r.reporterId()); out.writeUTF(r.reporterName());
        uuid(out, r.targetId()); out.writeUTF(r.targetName()); out.writeUTF(r.reason());
        out.writeLong(r.createdAt().toEpochMilli()); out.writeBoolean(r.closed());
        out.writeBoolean(r.assignee() != null);
        if (r.assignee() != null) { uuid(out, r.assignee().id()); out.writeUTF(r.assignee().name()); }
        out.writeUTF(r.priority().name()); out.writeInt(r.history().size());
        for (var e : r.history()) {
            out.writeLong(e.at().toEpochMilli()); uuid(out, e.staffId()); out.writeUTF(e.action().name()); out.writeUTF(e.detail());
        }
    }
}
