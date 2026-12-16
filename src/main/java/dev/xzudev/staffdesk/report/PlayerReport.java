package dev.xzudev.staffdesk.report;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable snapshot of a report; names reflect the time of submission. */
public record PlayerReport(long id, UUID reporterId, String reporterName, UUID targetId,
                           String targetName, String reason, Instant createdAt, boolean closed) {
    public static final int MAX_REASON_LENGTH = 256;

    public PlayerReport {
        if (id < 1) throw new IllegalArgumentException("Invalid report ID");
        Objects.requireNonNull(reporterId);
        Objects.requireNonNull(targetId);
        Objects.requireNonNull(createdAt);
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

    PlayerReport asClosed() {
        return new PlayerReport(id, reporterId, reporterName, targetId, targetName, reason, createdAt, true);
    }
}
