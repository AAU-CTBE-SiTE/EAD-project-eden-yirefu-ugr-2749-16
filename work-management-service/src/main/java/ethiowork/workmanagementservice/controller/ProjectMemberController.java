package ethiowork.workmanagementservice.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ethiowork.workmanagementservice.dto.AddProjectMemberRequest;
import ethiowork.workmanagementservice.dto.ProjectMemberResponse;
import ethiowork.workmanagementservice.security.AuthUser;
import ethiowork.workmanagementservice.service.ProjectMemberService;

@RestController
@RequestMapping("/api/projects/{projectId}/members")
public class ProjectMemberController {

    private final ProjectMemberService projectMemberService;

    public ProjectMemberController(ProjectMemberService projectMemberService) {
        this.projectMemberService = projectMemberService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectMemberResponse addMember(
            @PathVariable UUID projectId,
            @Valid @RequestBody AddProjectMemberRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectMemberService.addMember(projectId, request, AuthUser.from(jwt));
    }

    @GetMapping
    public List<ProjectMemberResponse> listMembers(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectMemberService.listMembers(projectId, AuthUser.from(jwt));
    }

    @DeleteMapping("/{employeeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(
            @PathVariable UUID projectId,
            @PathVariable UUID employeeId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        projectMemberService.removeMember(projectId, employeeId, AuthUser.from(jwt));
    }
}
