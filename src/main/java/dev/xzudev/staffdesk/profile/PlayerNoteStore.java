package dev.xzudev.staffdesk.profile;

import dev.xzudev.staffdesk.report.PlayerReport.Moderator;
import java.io.*;
import java.nio.file.*;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

/** Independent staff-only data file; never modifies reports.dat. */
public final class PlayerNoteStore {
    private static final int FORMAT = 0x53444E31;
    public static final int MAX_LENGTH = 512;
    public record Note(UUID playerId, Moderator author, Instant at, String text) {
        public Note {
            Objects.requireNonNull(playerId);
            Objects.requireNonNull(author);
            Objects.requireNonNull(at);
            text = Objects.requireNonNull(text).strip();
            if (text.isEmpty() || text.length() > MAX_LENGTH || text.codePoints().anyMatch(Character::isISOControl))
                throw new IllegalArgumentException("Invalid player note");
        }
    }

    private final Path file;
    private final Clock clock;
    private final List<Note> notes = new ArrayList<>();

    public PlayerNoteStore(Path directory, Clock clock) throws IOException {
        this.clock = Objects.requireNonNull(clock);
        Files.createDirectories(directory);
        file = directory.resolve("player-notes.dat");
        if (Files.notExists(file)) return;
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            if (in.readInt() != FORMAT) throw new IOException("Unknown player notes format");
            int count = in.readInt();
            if (count < 0) throw new IOException("Invalid note count");
            for (int i = 0; i < count; i++) {
                UUID player = uuid(in);
                var author = new Moderator(uuid(in), in.readUTF());
                notes.add(new Note(player, author, Instant.ofEpochMilli(in.readLong()), in.readUTF()));
            }
            if (in.read() != -1) throw new IOException("Trailing player note data");
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid player note record", ex);
        }
    }

    public synchronized List<Note> newestFirst(UUID playerId) {
        return notes.reversed().stream().filter(n -> n.playerId().equals(playerId)).toList();
    }

    public synchronized Note add(UUID playerId, Moderator author, String text) throws IOException {
        var note = new Note(playerId, author, Instant.ofEpochMilli(clock.millis()), text);
        Path tmp = Files.createTempFile(file.getParent(), "player-notes-", ".tmp");
        try {
            try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
                out.writeInt(FORMAT);
                out.writeInt(Math.incrementExact(notes.size()));
                for (var existing : notes) write(out, existing);
                write(out, note);
            }
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            notes.add(note);
            return note;
        } finally { Files.deleteIfExists(tmp); }
    }

    private static void write(DataOutputStream out, Note n) throws IOException {
        uuid(out, n.playerId());
        uuid(out, n.author().id());
        out.writeUTF(n.author().name());
        out.writeLong(n.at().toEpochMilli());
        out.writeUTF(n.text());
    }
    private static UUID uuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
    private static void uuid(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }
}
