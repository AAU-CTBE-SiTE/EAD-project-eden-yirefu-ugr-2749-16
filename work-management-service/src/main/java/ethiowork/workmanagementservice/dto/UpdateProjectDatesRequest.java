package ethiowork.workmanagementservice.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

public record UpdateProjectDatesRequest(
        @NotNull(message = "startDate is required.")
        LocalDate startDate,

        @NotNull(message = "endDate is required.")
        LocalDate endDate
) {
}
