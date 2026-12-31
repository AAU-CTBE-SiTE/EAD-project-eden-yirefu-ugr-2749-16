package ethiowork.workmanagementservice.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateProjectRequest(
        @NotBlank(message = "Project name is required.")
        @Size(max = 150, message = "Project name must not exceed 150 characters.")
        String name,

        @Size(max = 2000, message = "Description must not exceed 2000 characters.")
        String description,

        @NotNull(message = "clientId is required.")
        UUID clientId,

        @NotNull(message = "managerId is required.")
        UUID managerId,

        @NotNull(message = "startDate is required.")
        LocalDate startDate,

        @NotNull(message = "endDate is required.")
        LocalDate endDate,

        @NotNull(message = "budget is required.")
        @DecimalMin(value = "0.00", message = "Budget must not be negative.")
        @Digits(integer = 13, fraction = 2, message = "Budget must have at most 13 integer digits and 2 decimals.")
        BigDecimal budget
) {
}
