package ethiowork.workmanagementservice.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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

import ethiowork.workmanagementservice.dto.CreateTimesheetRequest;
import ethiowork.workmanagementservice.dto.TimesheetResponse;
import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;
import ethiowork.workmanagementservice.entity.Project;
import ethiowork.workmanagementservice.entity.TaskEntity;
import ethiowork.workmanagementservice.entity.Timesheet;
import ethiowork.workmanagementservice.entity.TimesheetStatus;
import ethiowork.workmanagementservice.exception.BusinessAccessDeniedException;
import ethiowork.workmanagementservice.exception.ResourceConflictException;
import ethiowork.workmanagementservice.exception.ResourceNotFoundException;
import ethiowork.workmanagementservice.repository.EmployeeRepository;
import ethiowork.workmanagementservice.repository.ProjectMemberRepository;
import ethiowork.workmanagementservice.repository.ProjectRepository;
import ethiowork.workmanagementservice.repository.TaskRepository;
import ethiowork.workmanagementservice.repository.TimesheetRepository;
import ethiowork.workmanagementservice.security.AuthUser;

@Service
public class TimesheetService {

    private static final BigDecimal MAX_DAILY_HOURS = new BigDecimal("24.00");
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "workDate", "hours", "status", "createdAt", "updatedAt"
    );

    private final TimesheetRepository timesheetRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final EmployeeRepository employeeRepository;
    private final TaskRepository taskRepository;
    private final AuditService auditService;
    private final Clock clock;

    public TimesheetService(
            TimesheetRepository timesheetRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            EmployeeRepository employeeRepository,
            TaskRepository taskRepository,
            AuditService auditService,
            Clock clock
    ) {
        this.timesheetRepository = timesheetRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.employeeRepository = employeeRepository;
        this.taskRepository = taskRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public TimesheetResponse submitTimesheet(CreateTimesheetRequest request, AuthUser actor) {
        if (!actor.isEmployee()) {
            throw new BusinessAccessDeniedException("Only employees can submit timesheets.");
        }
        Employee employee = employeeRepository.findByUserId(actor.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        if (!employee.isActive() || employee.getProvisioningStatus() != EmployeeProvisioningStatus.ACTIVE) {
            throw new ResourceConflictException("Only active employees can submit timesheets.");
        }
        LocalDate today = LocalDate.now(clock);
        // NFR-TST-02 / BR-12: workDate cannot be in the future (evaluated in Africa/Addis_Ababa via Clock).
        if (request.workDate().isAfter(today)) {
            throw new ResourceConflictException("Timesheet workDate cannot be in the future.");
        }
        if (request.hours().compareTo(BigDecimal.ZERO) <= 0
                || request.hours().compareTo(MAX_DAILY_HOURS) > 0) {
            throw new ResourceConflictException("Timesheet hours must be greater than 0 and at most 24.");
        }
        Project project = projectRepository.findById(request.projectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        // BR-11: Employee must be a member of the project.
        if (!projectMemberRepository.existsByProjectIdAndEmployeeId(project.getId(), employee.getId())) {
            throw new BusinessAccessDeniedException("You must be a member of this project to log time.");
        }
        if (request.taskId() != null) {
            TaskEntity task = taskRepository.findById(request.taskId())
                    .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
            if (!task.getProjectId().equals(project.getId())) {
                throw new ResourceConflictException("Specified task does not belong to the selected project.");
            }
        }
        // Note: FR-TS-05 (editing/resubmitting rejected timesheets) is unapproved and intentionally NOT implemented.
        Timesheet saved = timesheetRepository.saveAndFlush(new Timesheet(
                employee.getId(),
                project.getId(),
                request.taskId(),
                request.workDate(),
                request.hours(),
                request.description().trim()
        ));
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "TIMESHEET_SUBMITTED",
                "TIMESHEET",
                saved.getId(),
                "projectId=" + project.getId() + ",hours=" + saved.getHours()
        );
        return TimesheetResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<TimesheetResponse> listTimesheets(
            UUID projectId,
            UUID employeeId,
            TimesheetStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            Pageable pageable,
            AuthUser actor
    ) {
        Pageable safePageable = sanitizePageable(pageable);
        List<UUID> managedProjectIds = null;
        UUID selfEmployeeId = null;
        if (actor.isManager()) {
            managedProjectIds = projectRepository.findByManagerId(actor.userId()).stream()
                    .map(Project::getId)
                    .toList();
            if (managedProjectIds.isEmpty()) {
                return Page.empty(safePageable);
            }
        } else if (actor.isEmployee()) {
            Employee self = employeeRepository.findByUserId(actor.userId()).orElse(null);
            if (self == null) {
                return Page.empty(safePageable);
            }
            selfEmployeeId = self.getId();
        }
        List<UUID> finalManagedProjectIds = managedProjectIds;
        UUID finalSelfEmployeeId = selfEmployeeId;
        Specification<Timesheet> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (finalManagedProjectIds != null) {
                predicates.add(root.get("projectId").in(finalManagedProjectIds));
            } else if (finalSelfEmployeeId != null) {
                predicates.add(cb.equal(root.get("employeeId"), finalSelfEmployeeId));
            }
            if (projectId != null) {
                predicates.add(cb.equal(root.get("projectId"), projectId));
            }
            if (employeeId != null && !actor.isEmployee()) {
                predicates.add(cb.equal(root.get("employeeId"), employeeId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("workDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("workDate"), toDate));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return timesheetRepository.findAll(spec, safePageable).map(TimesheetResponse::from);
    }

    @Transactional(readOnly = true)
    public Page<TimesheetResponse> listOwnTimesheets(
            TimesheetStatus status,
            LocalDate fromDate,
            LocalDate toDate,
            Pageable pageable,
            AuthUser actor
    ) {
        if (!actor.isEmployee()) {
            throw new BusinessAccessDeniedException("Only employees can access /api/timesheets/me.");
        }
        return listTimesheets(null, null, status, fromDate, toDate, pageable, actor);
    }

    @Transactional(readOnly = true)
    public TimesheetResponse getTimesheetById(UUID timesheetId, AuthUser actor) {
        Timesheet ts = timesheetRepository.findById(timesheetId)
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet not found."));
        verifyReadAccess(ts, actor);
        return TimesheetResponse.from(ts);
    }

    @Transactional
    public TimesheetResponse approveTimesheet(UUID timesheetId, AuthUser actor) {
        Timesheet ts = timesheetRepository.findByIdForUpdate(timesheetId)
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet not found."));
        verifyReviewAuthority(ts, actor);
        if (ts.getStatus() != TimesheetStatus.SUBMITTED) {
            throw new ResourceConflictException("Only SUBMITTED timesheets can be approved.");
        }
        ts.setStatus(TimesheetStatus.APPROVED);
        ts.setReviewedBy(actor.userId());
        ts.setReviewedAt(clock.instant());
        ts.setRejectionReason(null);
        Timesheet saved = timesheetRepository.saveAndFlush(ts);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "TIMESHEET_APPROVED",
                "TIMESHEET",
                saved.getId(),
                "projectId=" + saved.getProjectId() + ",hours=" + saved.getHours()
        );
        return TimesheetResponse.from(saved);
    }

    @Transactional
    public TimesheetResponse rejectTimesheet(UUID timesheetId, String reason, AuthUser actor) {
        Timesheet ts = timesheetRepository.findByIdForUpdate(timesheetId)
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet not found."));
        verifyReviewAuthority(ts, actor);
        if (ts.getStatus() != TimesheetStatus.SUBMITTED) {
            throw new ResourceConflictException("Only SUBMITTED timesheets can be rejected.");
        }
        ts.setStatus(TimesheetStatus.REJECTED);
        ts.setReviewedBy(actor.userId());
        ts.setReviewedAt(clock.instant());
        ts.setRejectionReason(reason.trim());
        Timesheet saved = timesheetRepository.saveAndFlush(ts);
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "TIMESHEET_REJECTED",
                "TIMESHEET",
                saved.getId(),
                "projectId=" + saved.getProjectId()
        );
        return TimesheetResponse.from(saved);
    }

    private void verifyReadAccess(Timesheet ts, AuthUser actor) {
        if (actor.isAdmin()) {
            return;
        }
        if (actor.isManager()) {
            Project project = projectRepository.findById(ts.getProjectId())
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
            if (project.getManagerId().equals(actor.userId())) {
                return;
            }
        }
        if (actor.isEmployee()) {
            Employee self = employeeRepository.findByUserId(actor.userId())
                    .orElseThrow(() -> new BusinessAccessDeniedException("Access denied."));
            if (ts.getEmployeeId().equals(self.getId())) {
                return;
            }
        }
        throw new BusinessAccessDeniedException("You do not have access to this timesheet.");
    }

    private void verifyReviewAuthority(Timesheet ts, AuthUser actor) {
        if (!actor.isAdmin() && !actor.isManager()) {
            throw new BusinessAccessDeniedException("Only an administrator or the project's manager can review timesheets.");
        }
        Employee owner = employeeRepository.findById(ts.getEmployeeId()).orElse(null);
        if (owner != null && actor.userId().equals(owner.getUserId())) {
            throw new BusinessAccessDeniedException("Users cannot approve or reject their own timesheets.");
        }
        if (actor.isManager()) {
            // BR-23: Current project manager owns review authority (transfers on manager reassignment).
            Project project = projectRepository.findById(ts.getProjectId())
                    .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
            if (!project.getManagerId().equals(actor.userId())) {
                throw new BusinessAccessDeniedException("You are not the assigned manager for this project.");
            }
        }
    }

    private static Pageable sanitizePageable(Pageable pageable) {
        int page = Math.max(pageable.getPageNumber(), 0);
        int size = Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE);
        Sort sort = pageable.getSort();
        if (sort.isUnsorted()) {
            sort = Sort.by(Sort.Direction.DESC, "workDate");
        } else {
            for (Sort.Order order : sort) {
                if (!ALLOWED_SORT_PROPERTIES.contains(order.getProperty())) {
                    throw new IllegalArgumentException("Unsupported sort property: " + order.getProperty());
                }
            }
        }
        return PageRequest.of(page, size, sort);
    }
}
