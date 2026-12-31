package ethiowork.workmanagementservice.service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.workmanagementservice.dto.AddProjectMemberRequest;
import ethiowork.workmanagementservice.dto.ProjectMemberResponse;
import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;
import ethiowork.workmanagementservice.entity.Project;
import ethiowork.workmanagementservice.entity.ProjectMember;
import ethiowork.workmanagementservice.exception.BusinessAccessDeniedException;
import ethiowork.workmanagementservice.exception.ResourceConflictException;
import ethiowork.workmanagementservice.exception.ResourceNotFoundException;
import ethiowork.workmanagementservice.repository.EmployeeRepository;
import ethiowork.workmanagementservice.repository.ProjectMemberRepository;
import ethiowork.workmanagementservice.repository.ProjectRepository;
import ethiowork.workmanagementservice.security.AuthUser;

@Service
public class ProjectMemberService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final EmployeeRepository employeeRepository;
    private final AuditService auditService;

    public ProjectMemberService(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            EmployeeRepository employeeRepository,
            AuditService auditService
    ) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
    }

    @Transactional
    public ProjectMemberResponse addMember(
            UUID projectId,
            AddProjectMemberRequest request,
            AuthUser actor
    ) {
        Project project = findProjectOrThrow(projectId);
        requireAdminOrAssignedManager(project, actor, "Only an administrator or assigned manager can add project members.");
        Employee employee = employeeRepository.findById(request.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));
        // BR-16: Only active, fully provisioned EMPLOYEE records can be added to a project.
        if (!employee.isActive() || employee.getProvisioningStatus() != EmployeeProvisioningStatus.ACTIVE) {
            throw new ResourceConflictException("Only active, fully provisioned employees can be added to a project.");
        }
        if (projectMemberRepository.existsByProjectIdAndEmployeeId(projectId, employee.getId())) {
            throw new ResourceConflictException("Employee is already a member of this project.");
        }
        ProjectMember saved = projectMemberRepository.saveAndFlush(
                new ProjectMember(projectId, employee.getId(), actor.userId())
        );
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "PROJECT_MEMBER_ADDED",
                "PROJECT",
                projectId,
                "employeeId=" + employee.getId()
        );
        return ProjectMemberResponse.from(saved, employee);
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> listMembers(UUID projectId, AuthUser actor) {
        Project project = findProjectOrThrow(projectId);
        if (actor.isManager() && !project.getManagerId().equals(actor.userId())) {
            throw new BusinessAccessDeniedException("You do not manage this project.");
        }
        if (actor.isEmployee()) {
            Employee self = employeeRepository.findByUserId(actor.userId())
                    .orElseThrow(() -> new BusinessAccessDeniedException("Access denied."));
            if (!projectMemberRepository.existsByProjectIdAndEmployeeId(projectId, self.getId())) {
                throw new BusinessAccessDeniedException("You are not a member of this project.");
            }
        }
        List<ProjectMember> members = projectMemberRepository.findByProjectId(projectId);
        if (members.isEmpty()) {
            return List.of();
        }
        Set<UUID> employeeIds = members.stream().map(ProjectMember::getEmployeeId).collect(Collectors.toSet());
        Map<UUID, Employee> employees = employeeRepository.findAllById(employeeIds).stream()
                .collect(Collectors.toMap(Employee::getId, Function.identity()));
        return members.stream()
                .map(m -> ProjectMemberResponse.from(m, employees.get(m.getEmployeeId())))
                .toList();
    }

    @Transactional
    public void removeMember(UUID projectId, UUID employeeId, AuthUser actor) {
        Project project = findProjectOrThrow(projectId);
        requireAdminOrAssignedManager(project, actor, "Only an administrator or assigned manager can remove project members.");
        ProjectMember membership = projectMemberRepository.findByProjectIdAndEmployeeId(projectId, employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Project membership not found."));
        // Note: BR-27 (blocking removal with incomplete tasks) is unapproved and intentionally NOT enforced.
        projectMemberRepository.delete(membership);
        projectMemberRepository.flush();
        auditService.recordInCurrentTransaction(
                actor.userId(),
                "PROJECT_MEMBER_REMOVED",
                "PROJECT",
                projectId,
                "employeeId=" + employeeId
        );
    }

    private Project findProjectOrThrow(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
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
}
