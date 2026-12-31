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

import ethiowork.workmanagementservice.dto.CreateTaskRequest;
import ethiowork.workmanagementservice.dto.ReturnTaskRequest;
import ethiowork.workmanagementservice.dto.TaskResponse;
import ethiowork.workmanagementservice.dto.UpdateTaskStatusRequest;
import ethiowork.workmanagementservice.entity.TaskStatus;
import ethiowork.workmanagementservice.security.AuthUser;
import ethiowork.workmanagementservice.service.TaskService;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse createTask(
            @Valid @RequestBody CreateTaskRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return taskService.createTask(request, AuthUser.from(jwt));
    }

    @GetMapping
    public Page<TaskResponse> listTasks(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) UUID assigneeEmployeeId,
            @RequestParam(required = false) Boolean overdueOnly,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "deadline") Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return taskService.listTasks(projectId, status, assigneeEmployeeId, overdueOnly, search, pageable, AuthUser.from(jwt));
    }

    @GetMapping("/me")
    public Page<TaskResponse> listOwnTasks(
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) Boolean overdueOnly,
            @PageableDefault(size = 20, sort = "deadline") Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return taskService.listOwnTasks(status, overdueOnly, pageable, AuthUser.from(jwt));
    }

    @GetMapping("/{id}")
    public TaskResponse getTaskById(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return taskService.getTaskById(id, AuthUser.from(jwt));
    }

    @PatchMapping("/{id}/status")
    public TaskResponse updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTaskStatusRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return taskService.updateStatusByEmployee(id, request.status(), AuthUser.from(jwt));
    }

    @PostMapping("/{id}/approve")
    public TaskResponse approveTask(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return taskService.approveTask(id, AuthUser.from(jwt));
    }

    @PostMapping("/{id}/return")
    public TaskResponse returnTask(
            @PathVariable UUID id,
            @Valid @RequestBody ReturnTaskRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return taskService.returnTask(id, request.feedback(), AuthUser.from(jwt));
    }
}
