package ethiowork.workmanagementservice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import ethiowork.workmanagementservice.entity.ClientStatus;

public record UpdateClientRequest(
        @NotBlank(message = "Client name is required")
        @Size(max = 150, message = "Client name must not exceed 150 characters")
        String name,

        @Size(max = 120, message = "Contact name must not exceed 120 characters")
        String contactName,

        @Email(message = "Contact email must be valid")
        @Size(max = 255, message = "Contact email must not exceed 255 characters")
        String contactEmail,

        @Size(max = 40, message = "Contact phone must not exceed 40 characters")
        String contactPhone,

        @Size(max = 255, message = "Contact address must not exceed 255 characters")
        String contactAddress,

        @NotNull(message = "Client status is required")
        ClientStatus status
) {
}
