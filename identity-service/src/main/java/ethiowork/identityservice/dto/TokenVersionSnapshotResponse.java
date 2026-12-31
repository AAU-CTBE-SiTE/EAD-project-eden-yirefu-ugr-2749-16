package ethiowork.identityservice.dto;

import java.time.Instant;
import java.util.List;

public record TokenVersionSnapshotResponse(
        Instant generatedAt,
        int totalCount,
        List<TokenVersionEntry> accounts
) {
}
