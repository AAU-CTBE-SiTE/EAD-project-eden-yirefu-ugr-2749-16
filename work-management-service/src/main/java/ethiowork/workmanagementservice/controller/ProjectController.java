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

import ethiowork.workmanagementservice.dto.CreateProjectRequest;
import ethiowork.workmanagementservice.dto.ProjectDashboardResponse;
import ethiowork.workmanagementservice.dto.ProjectResponse;
import ethiowork.workmanagementservice.dto.ReassignProjectManagerRequest;
import ethiowork.workmanagementservice.dto.UpdateProjectDatesRequest;
import ethiowork.workmanagementservice.entity.ProjectStatus;
import ethiowork.workmanagementservice.security.AuthUser;
import ethiowork.workmanagementservice.service.ProjectService;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse createProject(
            @Valid @RequestBody CreateProjectRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectService.createProject(request, AuthUser.from(jwt));
    }

    @GetMapping
    public Page<ProjectResponse> listProjects(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) ProjectStatus status,
            @RequestParam(required = false) UUID clientId,
            @PageableDefault(size = 20, sort = "name") Pageable pageable,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectService.listProjects(search, status, clientId, pageable, AuthUser.from(jwt));
    }

    @GetMapping("/{id}")
    public ProjectResponse getProjectById(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectService.getProjectById(id, AuthUser.from(jwt));
    }

    @PatchMapping("/{id}/dates")
    public ProjectResponse updateProjectDates(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateProjectDatesRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectService.updateProjectDates(id, request, AuthUser.from(jwt));
    }

    @PatchMapping("/{id}/manager")
    public ProjectResponse reassignManager(
            @PathVariable UUID id,
            @Valid @RequestBody ReassignProjectManagerRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectService.reassignManager(id, request, AuthUser.from(jwt));
    }

    @PatchMapping("/{id}/complete")
    public ProjectResponse completeProject(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectService.completeProject(id, AuthUser.from(jwt));
    }

    @PatchMapping("/{id}/reopen")
    public ProjectResponse reopenProject(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectService.reopenProject(id, AuthUser.from(jwt));
    }

    @GetMapping("/{id}/dashboard")
    public ProjectDashboardResponse getProjectDashboard(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectService.getProjectDashboard(id, AuthUser.from(jwt));
    }
}
