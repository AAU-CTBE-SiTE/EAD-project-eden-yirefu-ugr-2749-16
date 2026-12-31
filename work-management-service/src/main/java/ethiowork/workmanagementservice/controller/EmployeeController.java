package ethiowork.workmanagementservice.controller;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ethiowork.workmanagementservice.dto.CreateEmployeeRequest;
import ethiowork.workmanagementservice.dto.EmployeeResponse;
import ethiowork.workmanagementservice.dto.RetryEmployeeRequest;
import ethiowork.workmanagementservice.dto.UpdateEmployeeRequest;
import ethiowork.workmanagementservice.dto.UpdateEmployeeStatusRequest;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;
import ethiowork.workmanagementservice.security.AuthUser;
import ethiowork.workmanagementservice.service.EmployeeService;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeResponse createEmployee(
            @Valid @RequestBody CreateEmployeeRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return employeeService.createEmployee(request, AuthUser.from(jwt).userId());
    }

    @GetMapping
    public Page<EmployeeResponse> listEmployees(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) EmployeeProvisioningStatus provisioningStatus,
            @PageableDefault(size = 20, sort = "fullName") Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return employeeService.listEmployees(search, active, provisioningStatus, pageable, AuthUser.from(jwt));
    }

    @GetMapping("/me")
    public EmployeeResponse getOwnProfile(@AuthenticationPrincipal Jwt jwt) {
        return employeeService.getOwnProfile(AuthUser.from(jwt).userId());
    }

    @GetMapping("/{id}")
    public EmployeeResponse getEmployeeById(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return employeeService.getEmployeeById(id, AuthUser.from(jwt));
    }

    @PatchMapping("/{id}")
    public EmployeeResponse updateEmployee(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateEmployeeRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return employeeService.updateEmployee(id, request, AuthUser.from(jwt).userId());
    }

    @PatchMapping("/{id}/status")
    public EmployeeResponse updateEmployeeStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateEmployeeStatusRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return employeeService.updateEmployeeStatus(id, request.active(), AuthUser.from(jwt).userId());
    }

    @PostMapping("/{id}/retry")
    public EmployeeResponse retryEmployee(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) RetryEmployeeRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        String password = request != null ? request.password() : null;
        return employeeService.retryEmployee(id, password, AuthUser.from(jwt).userId());
    }
}
