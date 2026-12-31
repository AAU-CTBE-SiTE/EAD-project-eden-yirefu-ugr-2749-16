package ethiowork.workmanagementservice.controller;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ethiowork.workmanagementservice.dto.ManagerChangeCheckRequest;
import ethiowork.workmanagementservice.dto.ManagerChangeCheckResponse;
import ethiowork.workmanagementservice.service.ManagerChangeReservationService;

@RestController
@RequestMapping("/internal/managers")
public class InternalManagerController {

    private final ManagerChangeReservationService reservationService;

    public InternalManagerController(ManagerChangeReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping("/{managerId}/change-requests")
    public ManagerChangeCheckResponse reserveAndCheckActiveProjects(
            @PathVariable UUID managerId,
            @Valid @RequestBody ManagerChangeCheckRequest request
    ) {
        return reservationService.reserveAndCheckActiveProjects(managerId, request);
    }

    @DeleteMapping("/{managerId}/change-requests/{requestId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void releaseReservation(
            @PathVariable UUID managerId,
            @PathVariable UUID requestId
    ) {
        reservationService.releaseReservation(managerId, requestId);
    }
}
