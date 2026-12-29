package ethiowork.workmanagementservice.security;

import java.time.Instant;
import java.util.List;

public record TokenVersionSnapshotResponse(
        Instant generatedAt,
        Integer totalCount,
        List<TokenVersionEntry> accounts
) {
}
