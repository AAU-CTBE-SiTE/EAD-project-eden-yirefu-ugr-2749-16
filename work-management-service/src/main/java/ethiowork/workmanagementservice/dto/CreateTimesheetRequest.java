package ethiowork.workmanagementservice.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTimesheetRequest(
        @NotNull(message = "projectId is required.")
        UUID projectId,

        UUID taskId,

        @NotNull(message = "workDate is required.")
        LocalDate workDate,

        @NotNull(message = "hours is required.")
        @DecimalMin(value = "0.01", message = "hours must be greater than 0.")
        @DecimalMax(value = "24.00", message = "hours must not exceed 24.")
        @Digits(integer = 2, fraction = 2, message = "hours must have at most 2 integer digits and 2 decimals.")
        BigDecimal hours,

        @NotBlank(message = "description is required.")
        @Size(max = 1000, message = "Description must not exceed 1000 characters.")
        String description
) {
}
