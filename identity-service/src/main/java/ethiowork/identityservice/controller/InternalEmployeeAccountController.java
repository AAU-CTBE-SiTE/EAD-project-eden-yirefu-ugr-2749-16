package ethiowork.identityservice.controller;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ethiowork.identityservice.dto.CreateEmployeeAccountInternalRequest;
import ethiowork.identityservice.dto.EmployeeAccountInternalResponse;
import ethiowork.identityservice.dto.UpdateAccountStatusRequest;
import ethiowork.identityservice.dto.UpdateEmployeeDetailsInternalRequest;
import ethiowork.identityservice.service.InternalEmployeeAccountService;
import ethiowork.identityservice.service.InternalEmployeeAccountService.ProvisioningResult;

@RestController
@RequestMapping("/internal/accounts/employees")
public class InternalEmployeeAccountController {

    private final InternalEmployeeAccountService internalEmployeeAccountService;

    public InternalEmployeeAccountController(InternalEmployeeAccountService internalEmployeeAccountService) {
        this.internalEmployeeAccountService = internalEmployeeAccountService;
    }

    @PostMapping
    public ResponseEntity<EmployeeAccountInternalResponse> createOrGet(
            @Valid @RequestBody CreateEmployeeAccountInternalRequest request
    ) {
        ProvisioningResult result = internalEmployeeAccountService.createOrGetEmployeeAccount(request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.account());
    }

    @GetMapping("/by-request/{requestId}")
    public EmployeeAccountInternalResponse getByProvisioningRequestId(@PathVariable UUID requestId) {
        return internalEmployeeAccountService.getByProvisioningRequestId(requestId);
    }

    @PatchMapping("/{userId}/complete-provisioning")
    public EmployeeAccountInternalResponse completeProvisioning(@PathVariable UUID userId) {
        return internalEmployeeAccountService.completeProvisioning(userId);
    }

    @PatchMapping("/{userId}/status")
    public EmployeeAccountInternalResponse updateStatus(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateAccountStatusRequest request
    ) {
        return internalEmployeeAccountService.updateEmployeeStatus(userId, request.active());
    }

    @PatchMapping("/{userId}/details")
    public EmployeeAccountInternalResponse updateDetails(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateEmployeeDetailsInternalRequest request
    ) {
        return internalEmployeeAccountService.updateEmployeeDetails(userId, request.fullName());
    }
}
