package ethiowork.identityservice.controller;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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

import ethiowork.identityservice.dto.AccountResponse;
import ethiowork.identityservice.dto.CreateAccountRequest;
import ethiowork.identityservice.dto.UpdateAccountRoleRequest;
import ethiowork.identityservice.dto.UpdateAccountStatusRequest;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.service.AccountService;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse createAccount(
            @Valid @RequestBody CreateAccountRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return accountService.createAccount(request, extractActorId(jwt));
    }

    @GetMapping
    public Page<AccountResponse> listAccounts(
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean active,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return accountService.listAccounts(role, active, pageable);
    }

    @GetMapping("/{id}")
    public AccountResponse getAccountById(@PathVariable UUID id) {
        return accountService.getAccountById(id);
    }

    @PatchMapping("/{id}/status")
    public AccountResponse updateAccountStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAccountStatusRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return accountService.updateAccountStatus(id, request.active(), extractActorId(jwt));
    }

    @PatchMapping("/{id}/role")
    public AccountResponse updateAccountRole(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAccountRoleRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return accountService.updateAccountRole(id, request.role(), extractActorId(jwt));
    }

    private static UUID extractActorId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            return null;
        }
        return UUID.fromString(jwt.getSubject());
    }
}
