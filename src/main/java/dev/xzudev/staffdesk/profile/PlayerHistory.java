package dev.xzudev.staffdesk.profile;

import dev.xzudev.staffdesk.report.PlayerReport;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Read-only projection of report snapshots. Lists retain the supplied display order. */
public record PlayerHistory(UUID playerId, List<PlayerReport> submitted, List<PlayerReport> against) {
    public PlayerHistory {
        Objects.requireNonNull(playerId);
        submitted = List.copyOf(submitted);
        against = List.copyOf(against);
    }

    public static PlayerHistory from(UUID playerId, List<PlayerReport> reports) {
        return new PlayerHistory(playerId,
                reports.stream().filter(r -> r.reporterId().equals(playerId)).toList(),
                reports.stream().filter(r -> r.targetId().equals(playerId)).toList());
    }

    public int total() { return submitted.size() + against.size(); }
    public long closed() {
        return submitted.stream().filter(PlayerReport::closed).count()
                + against.stream().filter(PlayerReport::closed).count();
    }
    public long open() { return total() - closed(); }
}
