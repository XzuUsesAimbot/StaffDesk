package dev.xzudev.staffdesk.report;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Immutable report snapshot; player names reflect the time of the action. */
public record PlayerReport(long id, UUID reporterId, String reporterName, UUID targetId,
                           String targetName, String reason, Instant createdAt, boolean closed,
                           Moderator assignee, Priority priority, List<Event> history) {
    public static final int MAX_REASON_LENGTH = 256;
    public static final int MAX_NOTE_LENGTH = 512;

    public enum Priority { LOW, NORMAL, HIGH, URGENT }
    public enum Action { CLAIM, UNCLAIM, ASSIGN, REASSIGN, PRIORITY, NOTE, RESOLVE }

    public record Moderator(UUID id, String name) {
        public Moderator {
            Objects.requireNonNull(id);
            name = text(name, 64);
        }
    }

    public record Event(Instant at, UUID staffId, Action action, String detail) {
        public Event {
            Objects.requireNonNull(at);
            Objects.requireNonNull(staffId);
            Objects.requireNonNull(action);
            detail = text(detail, MAX_NOTE_LENGTH);
        }
    }

    /** Defaults for new submissions and reports saved by StaffDesk 0.3.0. */
    public PlayerReport(long id, UUID reporterId, String reporterName, UUID targetId,
                        String targetName, String reason, Instant createdAt, boolean closed) {
        this(id, reporterId, reporterName, targetId, targetName, reason, createdAt,
                closed, null, Priority.NORMAL, List.of());
    }

    public PlayerReport {
        if (id < 1) throw new IllegalArgumentException("Invalid report ID");
        Objects.requireNonNull(reporterId);
        Objects.requireNonNull(targetId);
        Objects.requireNonNull(createdAt);
        Objects.requireNonNull(priority);
        history = List.copyOf(history);
        if (reporterId.equals(targetId)) throw new IllegalArgumentException("Self report");
        reporterName = text(reporterName, 64);
        targetName = text(targetName, 64);
        reason = text(reason, MAX_REASON_LENGTH);
    }

    private static String text(String value, int limit) {
        String stripped = Objects.requireNonNull(value).strip();
        if (stripped.isEmpty() || stripped.length() > limit || stripped.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid report text");
        }
        return stripped;
    }

    PlayerReport updated(Moderator moderator, Priority level, boolean resolved, Event event) {
        var events = new ArrayList<>(history);
        events.add(event);
        return new PlayerReport(id, reporterId, reporterName, targetId, targetName, reason,
                createdAt, resolved, moderator, level, events);
    }
}
