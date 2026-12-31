package ethiowork.workmanagementservice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import ethiowork.workmanagementservice.entity.Timesheet;
import ethiowork.workmanagementservice.entity.TimesheetStatus;

public record TimesheetResponse(
        UUID id,
        UUID employeeId,
        UUID projectId,
        UUID taskId,
        LocalDate workDate,
        BigDecimal hours,
        String description,
        TimesheetStatus status,
        UUID reviewedBy,
        Instant reviewedAt,
        String rejectionReason,
        Instant createdAt,
        Instant updatedAt
) {
    public static TimesheetResponse from(Timesheet ts) {
        return new TimesheetResponse(
                ts.getId(),
                ts.getEmployeeId(),
                ts.getProjectId(),
                ts.getTaskId(),
                ts.getWorkDate(),
                ts.getHours(),
                ts.getDescription(),
                ts.getStatus(),
                ts.getReviewedBy(),
                ts.getReviewedAt(),
                ts.getRejectionReason(),
                ts.getCreatedAt(),
                ts.getUpdatedAt()
        );
    }
}
