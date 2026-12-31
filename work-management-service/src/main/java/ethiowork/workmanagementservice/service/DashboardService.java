package ethiowork.workmanagementservice.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.workmanagementservice.dto.AdminDashboardResponse;
import ethiowork.workmanagementservice.dto.EmployeeDashboardResponse;
import ethiowork.workmanagementservice.dto.ManagerDashboardResponse;
import ethiowork.workmanagementservice.entity.ClientStatus;
import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.ProjectStatus;
import ethiowork.workmanagementservice.entity.TaskStatus;
import ethiowork.workmanagementservice.entity.TimesheetStatus;
import ethiowork.workmanagementservice.exception.BusinessAccessDeniedException;
import ethiowork.workmanagementservice.exception.ResourceNotFoundException;
import ethiowork.workmanagementservice.repository.ClientRepository;
import ethiowork.workmanagementservice.repository.EmployeeRepository;
import ethiowork.workmanagementservice.repository.ProjectMemberRepository;
import ethiowork.workmanagementservice.repository.ProjectRepository;
import ethiowork.workmanagementservice.repository.TaskRepository;
import ethiowork.workmanagementservice.repository.TimesheetRepository;
import ethiowork.workmanagementservice.security.AuthUser;

@Service
public class DashboardService {

    private final EmployeeRepository employeeRepository;
    private final ClientRepository clientRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final TimesheetRepository timesheetRepository;
    private final Clock clock;

    public DashboardService(
            EmployeeRepository employeeRepository,
            ClientRepository clientRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            TaskRepository taskRepository,
            TimesheetRepository timesheetRepository,
            Clock clock
    ) {
        this.employeeRepository = employeeRepository;
        this.clientRepository = clientRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.taskRepository = taskRepository;
        this.timesheetRepository = timesheetRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse getAdminDashboard(AuthUser actor) {
        if (!actor.isAdmin()) {
            throw new BusinessAccessDeniedException("Only administrators can view the admin dashboard.");
        }
        LocalDate today = LocalDate.now(clock);
        long totalEmployees = employeeRepository.count();
        long activeEmployees = employeeRepository.countByActiveTrue();
        long totalClients = clientRepository.count();
        long activeClients = clientRepository.countByStatus(ClientStatus.ACTIVE);
        long totalProjects = projectRepository.count();
        long activeProjects = projectRepository.countByStatus(ProjectStatus.ACTIVE);
        long completedProjects = projectRepository.countByStatus(ProjectStatus.COMPLETED);
        long totalTasks = taskRepository.count();
        BigDecimal approvedHours = timesheetRepository.sumHoursByStatus(TimesheetStatus.APPROVED);
        return new AdminDashboardResponse(
                totalEmployees,
                activeEmployees,
                totalEmployees - activeEmployees,
                totalClients,
                activeClients,
                totalProjects,
                activeProjects,
                completedProjects,
                totalTasks,
                taskRepository.countByStatus(TaskStatus.TODO),
                taskRepository.countByStatus(TaskStatus.IN_PROGRESS),
                taskRepository.countByStatus(TaskStatus.IN_REVIEW),
                taskRepository.countByStatus(TaskStatus.COMPLETED),
                taskRepository.countOverdueAll(today),
                timesheetRepository.countByStatus(TimesheetStatus.SUBMITTED),
                approvedHours != null ? approvedHours : BigDecimal.ZERO
        );
    }

    @Transactional(readOnly = true)
    public ManagerDashboardResponse getManagerDashboard(AuthUser actor) {
        if (!actor.isManager()) {
            throw new BusinessAccessDeniedException("Only managers can view the manager dashboard.");
        }
        UUID managerId = actor.userId();
        LocalDate today = LocalDate.now(clock);
        long teamMembers = projectMemberRepository.findDistinctEmployeeIdsManagedBy(managerId).size();
        BigDecimal approvedHours = timesheetRepository.sumHoursByManagerIdAndStatus(managerId, TimesheetStatus.APPROVED);
        return new ManagerDashboardResponse(
                projectRepository.countByManagerId(managerId),
                projectRepository.countByManagerIdAndStatus(managerId, ProjectStatus.ACTIVE),
                projectRepository.countByManagerIdAndStatus(managerId, ProjectStatus.COMPLETED),
                teamMembers,
                taskRepository.countByManagerId(managerId),
                taskRepository.countByManagerIdAndStatus(managerId, TaskStatus.TODO),
                taskRepository.countByManagerIdAndStatus(managerId, TaskStatus.IN_PROGRESS),
                taskRepository.countByManagerIdAndStatus(managerId, TaskStatus.IN_REVIEW),
                taskRepository.countByManagerIdAndStatus(managerId, TaskStatus.COMPLETED),
                taskRepository.countOverdueByManagerId(managerId, today),
                timesheetRepository.countByManagerIdAndStatus(managerId, TimesheetStatus.SUBMITTED),
                approvedHours != null ? approvedHours : BigDecimal.ZERO
        );
    }

    @Transactional(readOnly = true)
    public EmployeeDashboardResponse getEmployeeDashboard(AuthUser actor) {
        if (!actor.isEmployee()) {
            throw new BusinessAccessDeniedException("Only employees can view the employee dashboard.");
        }
        Employee employee = employeeRepository.findByUserId(actor.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee profile not found."));
        UUID employeeId = employee.getId();
        LocalDate today = LocalDate.now(clock);
        BigDecimal approvedHours = timesheetRepository.sumHoursByEmployeeIdAndStatus(employeeId, TimesheetStatus.APPROVED);
        return new EmployeeDashboardResponse(
                projectMemberRepository.countByEmployeeId(employeeId),
                taskRepository.countByAssigneeEmployeeId(employeeId),
                taskRepository.countByAssigneeEmployeeIdAndStatus(employeeId, TaskStatus.TODO),
                taskRepository.countByAssigneeEmployeeIdAndStatus(employeeId, TaskStatus.IN_PROGRESS),
                taskRepository.countByAssigneeEmployeeIdAndStatus(employeeId, TaskStatus.IN_REVIEW),
                taskRepository.countByAssigneeEmployeeIdAndStatus(employeeId, TaskStatus.COMPLETED),
                taskRepository.countOverdueByAssigneeEmployeeId(employeeId, today),
                timesheetRepository.countByEmployeeIdAndStatus(employeeId, TimesheetStatus.SUBMITTED),
                timesheetRepository.countByEmployeeIdAndStatus(employeeId, TimesheetStatus.APPROVED),
                timesheetRepository.countByEmployeeIdAndStatus(employeeId, TimesheetStatus.REJECTED),
                approvedHours != null ? approvedHours : BigDecimal.ZERO
        );
    }
}
