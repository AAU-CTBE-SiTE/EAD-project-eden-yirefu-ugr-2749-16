package ethiowork.workmanagementservice.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.workmanagementservice.dto.ClientProjectBrief;
import ethiowork.workmanagementservice.dto.ClientResponse;
import ethiowork.workmanagementservice.dto.CreateClientRequest;
import ethiowork.workmanagementservice.dto.UpdateClientRequest;
import ethiowork.workmanagementservice.entity.Client;
import ethiowork.workmanagementservice.entity.ClientStatus;
import ethiowork.workmanagementservice.entity.Project;
import ethiowork.workmanagementservice.exception.BusinessAccessDeniedException;
import ethiowork.workmanagementservice.exception.ResourceConflictException;
import ethiowork.workmanagementservice.exception.ResourceNotFoundException;
import ethiowork.workmanagementservice.repository.ClientRepository;
import ethiowork.workmanagementservice.repository.ProjectRepository;
import ethiowork.workmanagementservice.security.AuthUser;

@Service
public class ClientService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "name", "contactName", "status", "createdAt", "updatedAt"
    );

    private final ClientRepository clientRepository;
    private final ProjectRepository projectRepository;
    private final AuditService auditService;

    public ClientService(
            ClientRepository clientRepository,
            ProjectRepository projectRepository,
            AuditService auditService
    ) {
        this.clientRepository = clientRepository;
        this.projectRepository = projectRepository;
        this.auditService = auditService;
    }

    @Transactional
    public ClientResponse createClient(CreateClientRequest request, AuthUser actor) {
        requireAdmin(actor);
        String name = request.name().trim();
        if (clientRepository.existsByNameIgnoreCase(name)) {
            throw new ResourceConflictException("A client with this name already exists.");
        }
        Client client = new Client(
                name,
                normalizeOptional(request.contactName()),
                normalizeOptional(request.contactEmail()),
                normalizeOptional(request.contactPhone()),
                normalizeOptional(request.contactAddress()),
                ClientStatus.ACTIVE
        );
        Client saved = clientRepository.saveAndFlush(client);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "CLIENT_CREATED",
                "CLIENT",
                saved.getId(),
                "status=" + saved.getStatus()
        );
        return ClientResponse.from(saved, List.of());
    }

    @Transactional
    public ClientResponse updateClient(UUID clientId, UpdateClientRequest request, AuthUser actor) {
        requireAdmin(actor);
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client not found."));
        String name = request.name().trim();
        if (!client.getName().equalsIgnoreCase(name) && clientRepository.existsByNameIgnoreCase(name)) {
            throw new ResourceConflictException("A client with this name already exists.");
        }
        client.setName(name);
        client.setContactName(normalizeOptional(request.contactName()));
        client.setContactEmail(normalizeOptional(request.contactEmail()));
        client.setContactPhone(normalizeOptional(request.contactPhone()));
        client.setContactAddress(normalizeOptional(request.contactAddress()));
        if (request.status() != null) {
            client.setStatus(request.status());
        }
        Client saved = clientRepository.saveAndFlush(client);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "CLIENT_UPDATED",
                "CLIENT",
                saved.getId(),
                "status=" + saved.getStatus()
        );
        List<ClientProjectBrief> projects = projectRepository.findByClientId(saved.getId()).stream()
                .map(ClientProjectBrief::from)
                .toList();
        return ClientResponse.from(saved, projects);
    }

    @Transactional(readOnly = true)
    public Page<ClientResponse> listClients(
            String search,
            ClientStatus status,
            Pageable pageable,
            AuthUser actor
    ) {
        if (!actor.isAdmin() && !actor.isManager()) {
            throw new BusinessAccessDeniedException("Access denied.");
        }
        Pageable safePageable = sanitizePageable(pageable);
        List<UUID> managerClientIds = actor.isManager()
                ? projectRepository.findDistinctClientIdsByManagerId(actor.userId())
                : null;
        if (actor.isManager() && managerClientIds.isEmpty()) {
            return Page.empty(safePageable);
        }
        Specification<Client> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (managerClientIds != null) {
                predicates.add(root.get("id").in(managerClientIds));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("contactName")), pattern, '\\')
                ));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<Client> page = clientRepository.findAll(spec, safePageable);
        if (page.isEmpty()) {
            return page.map(c -> ClientResponse.from(c, List.of()));
        }
        List<UUID> pageClientIds = page.getContent().stream().map(Client::getId).toList();
        List<Project> relevantProjects = actor.isAdmin()
                ? projectRepository.findByClientIdIn(pageClientIds)
                : projectRepository.findByClientIdInAndManagerId(pageClientIds, actor.userId());
        Map<UUID, List<ClientProjectBrief>> briefsByClient = relevantProjects.stream()
                .collect(Collectors.groupingBy(
                        Project::getClientId,
                        Collectors.mapping(ClientProjectBrief::from, Collectors.toList())
                ));
        return page.map(client -> ClientResponse.from(
                client,
                briefsByClient.getOrDefault(client.getId(), Collections.emptyList())
        ));
    }

    @Transactional(readOnly = true)
    public ClientResponse getClientById(UUID clientId, AuthUser actor) {
        if (!actor.isAdmin() && !actor.isManager()) {
            throw new BusinessAccessDeniedException("Access denied.");
        }
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client not found."));
        if (actor.isManager() && !projectRepository.existsByClientIdAndManagerId(clientId, actor.userId())) {
            throw new BusinessAccessDeniedException("You do not manage any projects for this client.");
        }
        List<Project> projects = actor.isAdmin()
                ? projectRepository.findByClientId(clientId)
                : projectRepository.findByClientIdAndManagerId(clientId, actor.userId());
        return ClientResponse.from(
                client,
                projects.stream().map(ClientProjectBrief::from).toList()
        );
    }

    private static void requireAdmin(AuthUser actor) {
        if (!actor.isAdmin()) {
            throw new BusinessAccessDeniedException("Only administrators can modify clients.");
        }
    }

    private static Pageable sanitizePageable(Pageable pageable) {
        int page = Math.max(pageable.getPageNumber(), 0);
        int size = Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE);
        Sort sort = pageable.getSort();
        if (sort.isUnsorted()) {
            sort = Sort.by(Sort.Direction.ASC, "name");
        } else {
            for (Sort.Order order : sort) {
                if (!ALLOWED_SORT_PROPERTIES.contains(order.getProperty())) {
                    throw new IllegalArgumentException("Unsupported sort property: " + order.getProperty());
                }
            }
        }
        return PageRequest.of(page, size, sort);
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
