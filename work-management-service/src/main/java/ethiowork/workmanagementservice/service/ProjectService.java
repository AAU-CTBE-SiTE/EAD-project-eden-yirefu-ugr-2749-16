package ethiowork.workmanagementservice.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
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

import ethiowork.workmanagementservice.client.IdentityAccountClient;
import ethiowork.workmanagementservice.client.IdentityAccountClient.AccountSummaryResponse;
import ethiowork.workmanagementservice.client.IdentityAccountClient.IdentityUnavailableException;
import ethiowork.workmanagementservice.dto.CreateProjectRequest;
import ethiowork.workmanagementservice.dto.ProjectDashboardResponse;
import ethiowork.workmanagementservice.dto.ProjectResponse;
import ethiowork.workmanagementservice.dto.ReassignProjectManagerRequest;
import ethiowork.workmanagementservice.dto.UpdateProjectDatesRequest;
import ethiowork.workmanagementservice.entity.Client;
import ethiowork.workmanagementservice.entity.ClientStatus;
import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.Project;
import ethiowork.workmanagementservice.entity.ProjectMember;
import ethiowork.workmanagementservice.entity.ProjectStatus;
import ethiowork.workmanagementservice.entity.TaskStatus;
import ethiowork.workmanagementservice.entity.TimesheetStatus;
import ethiowork.workmanagementservice.exception.BusinessAccessDeniedException;
import ethiowork.workmanagementservice.exception.IdentitySyncException;
import ethiowork.workmanagementservice.exception.ResourceConflictException;
import ethiowork.workmanagementservice.exception.ResourceNotFoundException;
import ethiowork.workmanagementservice.repository.ClientRepository;
import ethiowork.workmanagementservice.repository.EmployeeRepository;
import ethiowork.workmanagementservice.repository.ManagerChangeCoordinationLockRepository;
import ethiowork.workmanagementservice.repository.ManagerChangeReservationRepository;
import ethiowork.workmanagementservice.repository.ProjectMemberRepository;
import ethiowork.workmanagementservice.repository.ProjectRepository;
import ethiowork.workmanagementservice.repository.TaskRepository;
import ethiowork.workmanagementservice.repository.TimesheetRepository;
import ethiowork.workmanagementservice.security.AuthUser;

@Service
public class ProjectService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "name", "status", "startDate", "endDate", "budget", "createdAt", "updatedAt"
    );

    private final ProjectRepository projectRepository;
    private final ClientRepository clientRepository;
    private final EmployeeRepository employeeRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final TimesheetRepository timesheetRepository;
    private final ManagerChangeReservationRepository reservationRepository;
    private final ManagerChangeCoordinationLockRepository coordinationLockRepository;
    private final IdentityAccountClient identityAccountClient;
    private final AuditService auditService;
    private final Clock clock;

    public ProjectService(
            ProjectRepository projectRepository,
            ClientRepository clientRepository,
            EmployeeRepository employeeRepository,
            ProjectMemberRepository projectMemberRepository,
            TaskRepository taskRepository,
            TimesheetRepository timesheetRepository,
            ManagerChangeReservationRepository reservationRepository,
            ManagerChangeCoordinationLockRepository coordinationLockRepository,
            IdentityAccountClient identityAccountClient,
            AuditService auditService,
            Clock clock
    ) {
        this.projectRepository = projectRepository;
        this.clientRepository = clientRepository;
        this.employeeRepository = employeeRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.taskRepository = taskRepository;
        this.timesheetRepository = timesheetRepository;
        this.reservationRepository = reservationRepository;
        this.coordinationLockRepository = coordinationLockRepository;
        this.identityAccountClient = identityAccountClient;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public ProjectResponse createProject(CreateProjectRequest request, AuthUser actor) {
        if (!actor.isAdmin()) {
            throw new BusinessAccessDeniedException("Only administrators can create projects.");
        }
        if (request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("endDate must be on or after startDate.");
        }
        Client client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ResourceNotFoundException("Client not found."));
        if (client.getStatus() != ClientStatus.ACTIVE) {
            throw new ResourceConflictException("Projects can only be created for ACTIVE clients.");
        }
        verifyActiveManagerAccountEligible(request.managerId());
        acquireCoordinationLock();
        verifyNoActiveManagerChangeReservation(request.managerId());

        Project project = new Project(
                request.name().trim(),
                normalizeOptional(request.description()),
                client.getId(),
                request.managerId(),
                request.startDate(),
                request.endDate(),
                request.budget(),
                actor.userId()
        );
        Project saved = projectRepository.saveAndFlush(project);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "PROJECT_CREATED",
                "PROJECT",
                saved.getId(),
                "clientId=" + client.getId() + ",managerId=" + request.managerId()
        );
        return ProjectResponse.fromFull(saved, client.getName());
    }

    @Transactional(readOnly = true)
    public Page<ProjectResponse> listProjects(
            String search,
            ProjectStatus status,
            UUID clientId,
            Pageable pageable,
            AuthUser actor
    ) {
        Pageable safePageable = sanitizePageable(pageable);
        List<UUID> employeeProjectIds = null;
        if (actor.isEmployee()) {
            Employee employee = employeeRepository.findByUserId(actor.userId())
                    .orElse(null);
            if (employee == null) {
                return Page.empty(safePageable);
            }
            employeeProjectIds = projectMemberRepository.findByEmployeeId(employee.getId()).stream()
                    .map(ProjectMember::getProjectId)
                    .toList();
            if (employeeProjectIds.isEmpty()) {
                return Page.empty(safePageable);
            }
        }
        List<UUID> finalEmployeeProjectIds = employeeProjectIds;
        Specification<Project> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (actor.isManager()) {
                predicates.add(cb.equal(root.get("managerId"), actor.userId()));
            } else if (actor.isEmployee()) {
                predicates.add(root.get("id").in(finalEmployeeProjectIds));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get("name")), pattern, '\\'));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (clientId != null && !actor.isEmployee()) {
                predicates.add(cb.equal(root.get("clientId"), clientId));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<Project> page = projectRepository.findAll(spec, safePageable);
        if (page.isEmpty()) {
            return Page.empty(safePageable);
        }
        Set<UUID> clientIds = page.getContent().stream().map(Project::getClientId).collect(Collectors.toSet());
        Map<UUID, String> clientNames = clientRepository.findAllById(clientIds).stream()
                .collect(Collectors.toMap(Client::getId, Client::getName));
        return page.map(p -> {
            String clientName = clientNames.getOrDefault(p.getClientId(), "Unknown");
            return actor.isEmployee()
                    ? ProjectResponse.fromEmployeeView(p, clientName)
                    : ProjectResponse.fromFull(p, clientName);
        });
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProjectById(UUID projectId, AuthUser actor) {
        Project project = findProjectOrThrow(projectId);
        verifyReadAccess(project, actor);
        String clientName = clientRepository.findById(project.getClientId())
                .map(Client::getName)
                .orElse("Unknown");
        return actor.isEmployee()
                ? ProjectResponse.fromEmployeeView(project, clientName)
                : ProjectResponse.fromFull(project, clientName);
    }

    @Transactional
    public ProjectResponse updateProjectDates(
            UUID projectId,
            UpdateProjectDatesRequest request,
            AuthUser actor
    ) {
        if (!actor.isAdmin()) {
            throw new BusinessAccessDeniedException("Only administrators can update project dates.");
        }
        if (request.endDate().isBefore(request.startDate())) {
            throw new IllegalArgumentException("endDate must be on or after startDate.");
        }
        Project project = findProjectForUpdateOrThrow(projectId);
        // BR-19: Existing task deadlines must remain within the updated project range.
        if (taskRepository.existsByProjectIdAndDeadlineBefore(projectId, request.startDate())
                || taskRepository.existsByProjectIdAndDeadlineAfter(projectId, request.endDate())) {
            throw new ResourceConflictException(
                    "Project dates cannot exclude existing task deadlines."
            );
        }
        LocalDate oldStart = project.getStartDate();
        LocalDate oldEnd = project.getEndDate();
        project.setStartDate(request.startDate());
        project.setEndDate(request.endDate());
        Project saved = projectRepository.saveAndFlush(project);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "PROJECT_DATES_UPDATED",
                "PROJECT",
                saved.getId(),
                "old=" + oldStart + ".." + oldEnd + ",new=" + request.startDate() + ".." + request.endDate()
        );
        String clientName = clientRepository.findById(saved.getClientId()).map(Client::getName).orElse("Unknown");
        return ProjectResponse.fromFull(saved, clientName);
    }

    @Transactional
    public ProjectResponse reassignManager(
            UUID projectId,
            ReassignProjectManagerRequest request,
            AuthUser actor
    ) {
        if (!actor.isAdmin()) {
            throw new BusinessAccessDeniedException("Only administrators can reassign project managers.");
        }
        Project project = findProjectForUpdateOrThrow(projectId);
        UUID previousManagerId = project.getManagerId();
        UUID newManagerId = request.managerId();
        if (previousManagerId.equals(newManagerId)) {
            throw new ResourceConflictException("Project is already assigned to this manager.");
        }
        // BR-23 / BR-25: Reassigning allowed for ACTIVE or COMPLETED projects, target must be active MANAGER
        // without an active manager-change reservation.
        verifyActiveManagerAccountEligible(newManagerId);
        acquireCoordinationLock();
        verifyNoActiveManagerChangeReservation(newManagerId);

        project.setManagerId(newManagerId);
        Project saved = projectRepository.saveAndFlush(project);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "PROJECT_MANAGER_REASSIGNED",
                "PROJECT",
                saved.getId(),
                "previousManagerId=" + previousManagerId + ",newManagerId=" + newManagerId
        );
        String clientName = clientRepository.findById(saved.getClientId()).map(Client::getName).orElse("Unknown");
        return ProjectResponse.fromFull(saved, clientName);
    }

    @Transactional
    public ProjectResponse completeProject(UUID projectId, AuthUser actor) {
        Project project = findProjectForUpdateOrThrow(projectId);
        requireAdminOrAssignedManager(project, actor, "Only an administrator or assigned manager can complete this project.");
        if (project.getStatus() == ProjectStatus.COMPLETED) {
            throw new ResourceConflictException("Project is already COMPLETED.");
        }
        // Note: BR-26 (blocking completion with incomplete tasks) is unapproved and intentionally NOT enforced.
        project.setStatus(ProjectStatus.COMPLETED);
        project.setCompletedAt(clock.instant());
        Project saved = projectRepository.saveAndFlush(project);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "PROJECT_COMPLETED",
                "PROJECT",
                saved.getId(),
                "previousStatus=ACTIVE"
        );
        String clientName = clientRepository.findById(saved.getClientId()).map(Client::getName).orElse("Unknown");
        return ProjectResponse.fromFull(saved, clientName);
    }

    @Transactional
    public ProjectResponse reopenProject(UUID projectId, AuthUser actor) {
        Project project = findProjectForUpdateOrThrow(projectId);
        requireAdminOrAssignedManager(project, actor, "Only an administrator or assigned manager can reopen this project.");
        if (project.getStatus() == ProjectStatus.ACTIVE) {
            throw new ResourceConflictException("Project is already ACTIVE.");
        }
        // BR-21 + FR-AU-09(a): Assigned manager must still be an active MANAGER with no active change reservation.
        verifyActiveManagerAccountEligible(project.getManagerId());
        acquireCoordinationLock();
        verifyNoActiveManagerChangeReservation(project.getManagerId());

        project.setStatus(ProjectStatus.ACTIVE);
        project.setCompletedAt(null);
        Project saved = projectRepository.saveAndFlush(project);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "PROJECT_REOPENED",
                "PROJECT",
                saved.getId(),
                "managerId=" + saved.getManagerId()
        );
        String clientName = clientRepository.findById(saved.getClientId()).map(Client::getName).orElse("Unknown");
        return ProjectResponse.fromFull(saved, clientName);
    }

    @Transactional(readOnly = true)
    public ProjectDashboardResponse getProjectDashboard(UUID projectId, AuthUser actor) {
        Project project = findProjectOrThrow(projectId);
        verifyReadAccess(project, actor);
        LocalDate today = LocalDate.now(clock);
        long memberCount = projectMemberRepository.countByProjectId(projectId);
        long totalTasks = taskRepository.countByProjectId(projectId);
        long todoTasks = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.TODO);
        long inProgressTasks = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.IN_PROGRESS);
        long inReviewTasks = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.IN_REVIEW);
        long completedTasks = taskRepository.countByProjectIdAndStatus(projectId, TaskStatus.COMPLETED);
        long overdueTasks = taskRepository.countOverdueByProjectId(projectId, today);
        BigDecimal approvedHours = timesheetRepository.sumHoursByProjectIdAndStatus(projectId, TimesheetStatus.APPROVED);
        return new ProjectDashboardResponse(
                project.getId(),
                project.getName(),
                project.getStatus(),
                memberCount,
                totalTasks,
                todoTasks,
                inProgressTasks,
                inReviewTasks,
                completedTasks,
                overdueTasks,
                approvedHours != null ? approvedHours : BigDecimal.ZERO
        );
    }

    private void verifyActiveManagerAccountEligible(UUID managerId) {
        AccountSummaryResponse summary;
        try {
            summary = identityAccountClient.getAccountSummary(managerId)
                    .orElseThrow(() -> new ResourceConflictException("Assigned manager account does not exist."));
        } catch (IdentityUnavailableException ex) {
            throw new IdentitySyncException(
                    "Unable to verify manager eligibility because Identity Service is unavailable.",
                    null,
                    null
            );
        }
        if (!summary.active() || !"MANAGER".equals(summary.role())) {
            throw new ResourceConflictException("Assigned user must be an active MANAGER account.");
        }
    }

    private void acquireCoordinationLock() {
        coordinationLockRepository.findByIdForUpdate((short) 1)
                .orElseThrow(() -> new IllegalStateException(
                        "Manager-change coordination lock row is missing."
                ));
    }

    private void verifyNoActiveManagerChangeReservation(UUID managerId) {
        if (reservationRepository.existsByManagerIdAndExpiresAtAfter(managerId, clock.instant())) {
            throw new ResourceConflictException(
                    "Target manager currently has an in-progress role or deactivation change."
            );
        }
    }

    private void verifyReadAccess(Project project, AuthUser actor) {
        if (actor.isAdmin()) {
            return;
        }
        if (actor.isManager() && project.getManagerId().equals(actor.userId())) {
            return;
        }
        if (actor.isEmployee()) {
            Employee employee = employeeRepository.findByUserId(actor.userId())
                    .orElseThrow(() -> new BusinessAccessDeniedException("Access denied."));
            if (projectMemberRepository.existsByProjectIdAndEmployeeId(project.getId(), employee.getId())) {
                return;
            }
        }
        throw new BusinessAccessDeniedException("You do not have access to this project.");
    }

    private static void requireAdminOrAssignedManager(Project project, AuthUser actor, String message) {
        if (actor.isAdmin()) {
            return;
        }
        if (actor.isManager() && project.getManagerId().equals(actor.userId())) {
            return;
        }
        throw new BusinessAccessDeniedException(message);
    }

    private Project findProjectOrThrow(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
    }

    private Project findProjectForUpdateOrThrow(UUID projectId) {
        return projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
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
