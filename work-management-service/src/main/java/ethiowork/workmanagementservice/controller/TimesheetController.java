package ethiowork.workmanagementservice.controller;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ethiowork.workmanagementservice.dto.CreateTimesheetRequest;
import ethiowork.workmanagementservice.dto.RejectTimesheetRequest;
import ethiowork.workmanagementservice.dto.TimesheetResponse;
import ethiowork.workmanagementservice.entity.TimesheetStatus;
import ethiowork.workmanagementservice.security.AuthUser;
import ethiowork.workmanagementservice.service.TimesheetService;

@RestController
@RequestMapping("/api/timesheets")
public class TimesheetController {

    private final TimesheetService timesheetService;

    public TimesheetController(TimesheetService timesheetService) {
        this.timesheetService = timesheetService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TimesheetResponse submitTimesheet(
            @Valid @RequestBody CreateTimesheetRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return timesheetService.submitTimesheet(request, AuthUser.from(jwt));
    }

    @GetMapping
    public Page<TimesheetResponse> listTimesheets(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(required = false) TimesheetStatus status,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @PageableDefault(size = 20, sort = "workDate") Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return timesheetService.listTimesheets(projectId, employeeId, status, fromDate, toDate, pageable, AuthUser.from(jwt));
    }

    @GetMapping("/me")
    public Page<TimesheetResponse> listOwnTimesheets(
            @RequestParam(required = false) TimesheetStatus status,
            @RequestParam(required = false) LocalDate fromDate,
            @RequestParam(required = false) LocalDate toDate,
            @PageableDefault(size = 20, sort = "workDate") Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return timesheetService.listOwnTimesheets(status, fromDate, toDate, pageable, AuthUser.from(jwt));
    }

    @GetMapping("/{id}")
    public TimesheetResponse getTimesheetById(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return timesheetService.getTimesheetById(id, AuthUser.from(jwt));
    }

    @PostMapping("/{id}/approve")
    public TimesheetResponse approveTimesheet(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return timesheetService.approveTimesheet(id, AuthUser.from(jwt));
    }

    @PostMapping("/{id}/reject")
    public TimesheetResponse rejectTimesheet(
            @PathVariable UUID id,
            @Valid @RequestBody RejectTimesheetRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return timesheetService.rejectTimesheet(id, request.reason(), AuthUser.from(jwt));
    }
}
