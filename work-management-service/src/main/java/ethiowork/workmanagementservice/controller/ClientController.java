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

import ethiowork.workmanagementservice.dto.ClientResponse;
import ethiowork.workmanagementservice.dto.CreateClientRequest;
import ethiowork.workmanagementservice.dto.UpdateClientRequest;
import ethiowork.workmanagementservice.entity.ClientStatus;
import ethiowork.workmanagementservice.security.AuthUser;
import ethiowork.workmanagementservice.service.ClientService;

@RestController
@RequestMapping("/api/clients")
public class ClientController {

    private final ClientService clientService;

    public ClientController(ClientService clientService) {
        this.clientService = clientService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClientResponse createClient(
            @Valid @RequestBody CreateClientRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return clientService.createClient(request, AuthUser.from(jwt));
    }

    @GetMapping
    public Page<ClientResponse> listClients(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) ClientStatus status,
            @PageableDefault(size = 20, sort = "name") Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return clientService.listClients(search, status, pageable, AuthUser.from(jwt));
    }

    @GetMapping("/{id}")
    public ClientResponse getClientById(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return clientService.getClientById(id, AuthUser.from(jwt));
    }

    @PatchMapping("/{id}")
    public ClientResponse updateClient(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateClientRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return clientService.updateClient(id, request, AuthUser.from(jwt));
    }
}
