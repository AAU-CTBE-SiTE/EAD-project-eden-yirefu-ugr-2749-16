package ethiowork.workmanagementservice.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.workmanagementservice.entity.AuditRecord;
import ethiowork.workmanagementservice.repository.AuditRecordRepository;
import ethiowork.workmanagementservice.security.TraceIdFilter;

/**
 * Append-only audit writer (FR-AUD-01 to FR-AUD-07).
 * Never store passwords, JWTs, service keys, or sensitive request bodies in details.
 */
@Service
public class AuditService {

    private static final int MAX_DETAILS_LENGTH = 500;
    private final AuditRecordRepository auditRecordRepository;

    public AuditService(AuditRecordRepository auditRecordRepository) {
        this.auditRecordRepository = auditRecordRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public AuditRecord recordInCurrentTransaction(
            UUID actorId,
            String action,
            String entityType,
            UUID entityId,
            String details
    ) {
        String safeDetails = details == null
                ? null
                : (details.length() > MAX_DETAILS_LENGTH ? details.substring(0, MAX_DETAILS_LENGTH) : details);
        return auditRecordRepository.save(new AuditRecord(
                actorId,
                action,
                entityType,
                entityId,
                TraceIdFilter.currentTraceId(),
                safeDetails
        ));
    }
}
