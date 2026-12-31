package ethiowork.workmanagementservice.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.workmanagementservice.dto.CreateTaskRequest;
import ethiowork.workmanagementservice.dto.TaskResponse;
import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.Project;
import ethiowork.workmanagementservice.entity.ProjectStatus;
import ethiowork.workmanagementservice.entity.TaskEntity;
import ethiowork.workmanagementservice.entity.TaskStatus;
import ethiowork.workmanagementservice.exception.BusinessAccessDeniedException;
import ethiowork.workmanagementservice.exception.ResourceConflictException;
import ethiowork.workmanagementservice.exception.ResourceNotFoundException;
import ethiowork.workmanagementservice.repository.EmployeeRepository;
import ethiowork.workmanagementservice.repository.ProjectMemberRepository;
import ethiowork.workmanagementservice.repository.ProjectRepository;
import ethiowork.workmanagementservice.repository.TaskRepository;
import ethiowork.workmanagementservice.security.AuthUser;

@Service
public class TaskService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "title", "deadline", "status", "createdAt", "updatedAt"
    );

    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final EmployeeRepository employeeRepository;
    private final AuditService auditService;
    private final Clock clock;

    public TaskService(
            TaskRepository taskRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            EmployeeRepository employeeRepository,
            AuditService auditService,
            Clock clock
    ) {
        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public TaskResponse createTask(CreateTaskRequest request, AuthUser actor) {
        // BR-02 / FR-TK-01: Only the assigned project MANAGER may create tasks (ADMIN and EMPLOYEE are forbidden).
        if (!actor.isManager()) {
            throw new BusinessAccessDeniedException("Only the project's assigned manager can create tasks.");
        }
        Project project = projectRepository.findById(request.projectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getManagerId().equals(actor.userId())) {
            throw new BusinessAccessDeniedException("You are not the assigned manager for this project.");
        }
        if (project.getStatus() != ProjectStatus.ACTIVE) {
            throw new ResourceConflictException("Tasks can only be created for ACTIVE projects.");
        }
        // BR-03: Task deadline must fall within project startDate..endDate.
        if (request.deadline().isBefore(project.getStartDate())
                || request.deadline().isAfter(project.getEndDate())) {
            throw new ResourceConflictException("Task deadline must fall within the project date range.");
        }
        // BR-06: Assignee must be a member of the project.
        if (!projectMemberRepository.existsByProjectIdAndEmployeeId(project.getId(), request.assigneeEmployeeId())) {
            throw new ResourceConflictException("Assignee must be an active member of this project.");
        }
        // Note: BR-28 (task reassignment) is unapproved and intentionally NOT implemented.
        TaskEntity saved = taskRepository.saveAndFlush(new TaskEntity(
                project.getId(),
                request.title().trim(),
                normalizeOptional(request.description()),
                request.deadline(),
                request.assigneeEmployeeId(),
                actor.userId()
        ));
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "TASK_CREATED",
                "TASK",
                saved.getId(),
                "projectId=" + project.getId() + ",assigneeId=" + request.assigneeEmployeeId()
        );
        return TaskResponse.from(saved, LocalDate.now(clock));
    }

    @Transactional(readOnly = true)
    public Page<TaskResponse> listTasks(
            UUID projectId,
            TaskStatus status,
            UUID assigneeEmployeeId,
            Boolean overdueOnly,
            String search,
            Pageable pageable,
            AuthUser actor
    ) {
        Pageable safePageable = sanitizePageable(pageable);
        LocalDate today = LocalDate.now(clock);
        UUID selfEmployeeId = null;
        List<UUID> managedProjectIds = null;
        if (actor.isManager()) {
            managedProjectIds = projectRepository.findByManagerId(actor.userId()).stream()
                    .map(Project::getId)
                    .toList();
            if (managedProjectIds.isEmpty()) {
                return Page.empty(safePageable);
            }
        } else if (actor.isEmployee()) {
            Employee employee = employeeRepository.findByUserId(actor.userId()).orElse(null);
            if (employee == null) {
                return Page.empty(safePageable);
            }
            selfEmployeeId = employee.getId();
        }
        List<UUID> finalManagedProjectIds = managedProjectIds;
        UUID finalSelfEmployeeId = selfEmployeeId;
        Specification<TaskEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (finalManagedProjectIds != null) {
                predicates.add(root.get("projectId").in(finalManagedProjectIds));
            } else if (finalSelfEmployeeId != null) {
                predicates.add(cb.equal(root.get("assigneeEmployeeId"), finalSelfEmployeeId));
            }
            if (projectId != null) {
                predicates.add(cb.equal(root.get("projectId"), projectId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (assigneeEmployeeId != null && !actor.isEmployee()) {
                predicates.add(cb.equal(root.get("assigneeEmployeeId"), assigneeEmployeeId));
            }
            if (Boolean.TRUE.equals(overdueOnly)) {
                predicates.add(cb.notEqual(root.get("status"), TaskStatus.COMPLETED));
                predicates.add(cb.lessThan(root.get("deadline"), today));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.like(cb.lower(root.get("title")), pattern, '\\'));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return taskRepository.findAll(spec, safePageable).map(t -> TaskResponse.from(t, today));
    }

    @Transactional(readOnly = true)
    public Page<TaskResponse> listOwnTasks(
            TaskStatus status,
            Boolean overdueOnly,
            Pageable pageable,
            AuthUser actor
    ) {
        if (!actor.isEmployee()) {
            throw new BusinessAccessDeniedException("Only employees can access /api/tasks/me.");
        }
        return listTasks(null, status, null, overdueOnly, null, pageable, actor);
    }

    @Transactional(readOnly = true)
    public TaskResponse getTaskById(UUID taskId, AuthUser actor) {
        TaskEntity task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        verifyReadAccess(task, actor);
        return TaskResponse.from(task, LocalDate.now(clock));
    }

    @Transactional
    public TaskResponse updateStatusByEmployee(UUID taskId, TaskStatus nextStatus, AuthUser actor) {
        if (!actor.isEmployee()) {
            throw new BusinessAccessDeniedException("Only the assigned employee can update task execution status.");
        }
        TaskEntity task = taskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        Employee self = employeeRepository.findByUserId(actor.userId())
                .orElseThrow(() -> new BusinessAccessDeniedException("Access denied."));
        if (!task.getAssigneeEmployeeId().equals(self.getId())) {
            throw new BusinessAccessDeniedException("You are not assigned to this task.");
        }
        // BR-08 / FR-TK-04: Strict employee transitions: TODO -> IN_PROGRESS, IN_PROGRESS -> IN_REVIEW.
        boolean valid = (task.getStatus() == TaskStatus.TODO && nextStatus == TaskStatus.IN_PROGRESS)
                || (task.getStatus() == TaskStatus.IN_PROGRESS && nextStatus == TaskStatus.IN_REVIEW);
        if (!valid) {
            throw new ResourceConflictException(
                    "Invalid task status transition from " + task.getStatus() + " to " + nextStatus + "."
            );
        }
        TaskStatus previous = task.getStatus();
        task.setStatus(nextStatus);
        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "TASK_STATUS_UPDATED",
                "TASK",
                saved.getId(),
                "from=" + previous + ",to=" + nextStatus
        );
        return TaskResponse.from(saved, LocalDate.now(clock));
    }

    @Transactional
    public TaskResponse approveTask(UUID taskId, AuthUser actor) {
        TaskEntity task = taskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        requireAssignedProjectManager(task, actor, "Only the project's assigned manager can approve tasks.");
        if (task.getStatus() != TaskStatus.IN_REVIEW) {
            throw new ResourceConflictException("Only tasks in IN_REVIEW status can be approved.");
        }
        task.setStatus(TaskStatus.COMPLETED);
        task.setLastReviewedBy(actor.userId());
        task.setLastReviewedAt(clock.instant());
        task.setReviewFeedback(null);
        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "TASK_APPROVED",
                "TASK",
                saved.getId(),
                "status=COMPLETED"
        );
        return TaskResponse.from(saved, LocalDate.now(clock));
    }

    @Transactional
    public TaskResponse returnTask(UUID taskId, String feedback, AuthUser actor) {
        TaskEntity task = taskRepository.findByIdForUpdate(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        requireAssignedProjectManager(task, actor, "Only the project's assigned manager can return tasks.");
        if (task.getStatus() != TaskStatus.IN_REVIEW) {
            throw new ResourceConflictException("Only tasks in IN_REVIEW status can be returned for revision.");
        }
        task.setStatus(TaskStatus.IN_PROGRESS);
        task.setLastReviewedBy(actor.userId());
        task.setLastReviewedAt(clock.instant());
        task.setReviewFeedback(feedback.trim());
        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "TASK_RETURNED",
                "TASK",
                saved.getId(),
                "status=IN_PROGRESS"
        );
        return TaskResponse.from(saved, LocalDate.now(clock));
    }

    private void verifyReadAccess(TaskEntity task, AuthUser actor) {
        if (actor.isAdmin()) {
            return;
        }
        if (actor.isManager()) {
            Project project = projectRepository.findById(task.getProjectId())
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
            if (project.getManagerId().equals(actor.userId())) {
                return;
            }
        }
        if (actor.isEmployee()) {
            Employee self = employeeRepository.findByUserId(actor.userId())
                    .orElseThrow(() -> new BusinessAccessDeniedException("Access denied."));
            if (task.getAssigneeEmployeeId().equals(self.getId())) {
                return;
            }
        }
        throw new BusinessAccessDeniedException("You do not have access to this task.");
    }

    private void requireAssignedProjectManager(TaskEntity task, AuthUser actor, String message) {
        if (!actor.isManager()) {
            throw new BusinessAccessDeniedException(message);
        }
        Project project = projectRepository.findById(task.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getManagerId().equals(actor.userId())) {
            throw new BusinessAccessDeniedException("You are not the assigned manager for this project.");
        }
    }

    private static Pageable sanitizePageable(Pageable pageable) {
        int page = Math.max(pageable.getPageNumber(), 0);
        int size = Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE);
        Sort sort = pageable.getSort();
        if (sort.isUnsorted()) {
            sort = Sort.by(Sort.Direction.ASC, "deadline");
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
