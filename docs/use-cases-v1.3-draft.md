EthioWork AI — Use Cases v1.3 | DRAFT — NOT APPROVED (INDEPENDENT REVIEW PENDING)

EthioWork AI — Use Cases v1.3

Document field

Value

Project

EthioWork AI

Document

Use Cases

Phase

Phase 0 — Requirements and Documentation

Task

Task 2 — Use Cases and Demonstration Script

Requirements baseline

EthioWork AI: Requirements v0.6

Version

v1.3

Status

DRAFT — NOT APPROVED (INDEPENDENT REVIEW PENDING)

Prepared

2026-12-23

1. Purpose

This document describes how the three human roles interact with EthioWork AI and how the AI assistant supports each role within that user's authorized access.

It defines:

Actors and their responsibilities.

The system's main use cases.

Preconditions and expected outcomes.

Main success flows.

Alternative and failure scenarios.

Traceability to the approved requirements.

Requirements v0.6 is the authoritative source of truth. This document does not introduce new business rules. Situations that are not fully defined in v0.6 are identified as open questions or design questions.

2. System overview

EthioWork AI is an AI-powered outsourcing and workforce management platform. It supports an outsourcing company's management of clients, employees, projects, tasks, timesheets, work progress, and reports.

The system provides a central place to manage work that might otherwise be coordinated through spreadsheets, messages, and manual reports.

The AI assistant helps users understand application data by retrieving information through authorized application operations. It must not invent business statistics or bypass normal access restrictions.

3. Actors

3.1 ADMIN

The ADMIN is responsible for company-wide administration.

Main responsibilities:

Create and manage user accounts.

Assign and change permitted account roles.

Manage employee profiles.

Create and manage clients.

Create and manage projects.

Assign or reassign project managers.

Manage project dates within the approved business rules.

View company-wide reports.

Approve or reject timesheets across the company.

Restrictions:

ADMIN does not approve or return employee tasks.

ADMIN does not perform employee task-progress updates.

ADMIN's timesheet review authority does not make ADMIN a task reviewer.

3.2 MANAGER

The MANAGER is responsible for projects assigned to that manager.

Main responsibilities:

View and manage assigned projects.

Add or remove employees from managed projects.

Create tasks and assign them to eligible project employees.

Monitor project and task progress.

Review employee-submitted work.

Approve or return tasks with feedback.

Review timesheets for managed projects.

Generate project reports.

Use the AI assistant with access limited to authorized projects and data.

Restrictions:

A manager cannot manage projects outside their assigned scope.

A manager cannot assign a task to an employee who is not a member of the relevant project.

A manager cannot review timesheets outside their authorized project scope.

3.3 EMPLOYEE

The EMPLOYEE performs assigned project work.

Main responsibilities:

View assigned projects and tasks.

Update the progress of tasks assigned to them.

Submit completed work for manager review.

Record and submit working hours through timesheets.

View personal work history.

Use the AI assistant for personal work information.

Restrictions:

An employee can update only their own assigned tasks.

An employee can submit only their own timesheets.

An employee cannot approve their own timesheets.

Employee AI access is limited to their own tasks, timesheets, and personal work summaries.

3.4 AI assistant

The AI assistant is a system capability, not a fourth human account role.

It operates on behalf of the currently authenticated user. It uses application tools to retrieve relevant data and must respect the user's existing permissions.

The assistant:

Answers questions using actual application data.

Uses authorized data only.

Provides summaries and insights based on retrieved information.

Identifies the tools used for each response in the AI interface.

Handles model or service unavailability gracefully.

The assistant does not:

Create its own authorization rules.

Grant users additional permissions.

Retrieve information outside the caller's access scope.

Invent project, task, or timesheet statistics.

4. Use-case inventory

ID

Use case

Primary actor

UC-01

Log in

ADMIN, MANAGER, EMPLOYEE

UC-02

Log out

ADMIN, MANAGER, EMPLOYEE

UC-03

Manage user accounts

ADMIN

UC-04

Manage employee profiles

ADMIN

UC-05

Manage clients

ADMIN

UC-06

Create a project

ADMIN

UC-07

View and filter projects

ADMIN, MANAGER, EMPLOYEE

UC-08

Manage project members

ADMIN, MANAGER

UC-09

Update project information and manager assignment

ADMIN

UC-10

Reopen a completed project

ADMIN, assigned MANAGER

UC-11

Create and assign tasks

MANAGER

UC-12

Update an assigned task

EMPLOYEE

UC-13

Review submitted work

MANAGER

UC-14

Submit a timesheet

EMPLOYEE

UC-15

Review a timesheet

ADMIN, MANAGER

UC-16

View role-scoped dashboards and reports

ADMIN, MANAGER, EMPLOYEE

UC-17

Ask the AI assistant a question

ADMIN, MANAGER, EMPLOYEE

UC-18

View AI response and supporting information

ADMIN, MANAGER, EMPLOYEE

UC-19

Enforce access restrictions

All authenticated roles

UC-20

Record business audit events and security logs

System capability

5. Detailed use cases

UC-01 — Log in

Primary actors: ADMIN, MANAGER, EMPLOYEE

Purpose: Allow an existing user to access the platform using their account credentials.

Preconditions:

The user account exists.

The user is eligible to log in.

Main flow:

The user opens the login page.

The user enters their credentials.

The system validates the credentials.

The system authenticates the user.

The system provides the authenticated session/token according to the authentication requirements.

The user is directed to the appropriate role-based application experience.

Alternative and failure scenarios:

Incorrect credentials: access is denied and a generic login error is displayed.

Deactivated or otherwise ineligible account: access is denied.

Authentication service unavailable: the application displays an appropriate error rather than treating the user as authenticated.

Postcondition: An eligible user is authenticated, or access is denied.

Requirement traceability: FR-AU-01, FR-AU-02, FR-AU-03, FR-AU-06, FR-AU-08; relevant security requirements.

UC-02 — Log out

Primary actors: ADMIN, MANAGER, EMPLOYEE

Purpose: Allow an authenticated user to end their application session.

Preconditions: The user is authenticated.

Main flow:

The user selects the logout action.

The application ends the user's authenticated client session according to the chosen token-handling approach.

The user is returned to the login experience.

Protected application screens are no longer accessible without authentication.

Alternative scenario: If the user is already unauthenticated, protected screens remain inaccessible.

Postcondition: The user is no longer able to use the current authenticated client session.

Requirement traceability: FR-FE-01 and applicable authentication and protected-route requirements.

UC-03 — Manage user accounts

Primary actor: ADMIN

Purpose: Allow ADMIN to create and manage accounts for platform users, including permitted role and account-status changes.

Preconditions:

ADMIN is authenticated.

ADMIN has permission to manage user accounts.

Main flow — ordinary account management:

ADMIN opens user management.

ADMIN views the available accounts.

ADMIN chooses to create or update an account.

ADMIN supplies the required account information and permitted role.

The system validates the information.

The system saves the account change.

The updated account information is displayed.

Alternative and failure scenarios:

Required information is missing or invalid: the system rejects the request and reports validation errors.

An account conflicts with an existing account constraint: the system reports the conflict.

An unauthorized role attempts the operation: access is denied.

A role change or deactivation would violate the last-active-ADMIN protection: the system rejects the operation.

A user is deactivated: the account must no longer be eligible for normal login.

Manager account-status workflow — temporary restriction and completion:

When ADMIN initiates a manager deactivation or demotion that requires existing project responsibilities to be addressed:

The restriction does not automatically deactivate the manager's account, change the manager's role or remove the manager's existing project access. It blocks only (1) assigning a new project to the manager, (2) reassigning an existing project's manager to that manager, and (3) reopening a completed project under that manager's responsibility while the account-status workflow is being processed.

The restriction does not prevent ADMIN from reassigning existing projects away from the temporarily restricted manager through UC-09. Until an individual reassignment completes, the existing project assignment and the manager's current access remain unchanged.

The system identifies the manager's existing ACTIVE projects.

If one or more ACTIVE projects remain assigned to the manager, the manager-change workflow is cancelled. The system informs ADMIN which ACTIVE projects must be reassigned first.

The manager's account status and role remain unchanged. ADMIN must reassign the identified projects through UC-09 before initiating a new manager deactivation or demotion request.

When no ACTIVE projects are assigned to the manager at the time the workflow checks, the requested account-status or role change can complete.

If the change completes, the requested account-status or role change takes effect and the applicable token-revocation requirements apply.

The system records the completed change according to the approved audit requirements.

Manager account-status workflow — cancellation and failure:

If the workflow is cancelled because ACTIVE projects remain, the manager's previous account status, role and permissions remain unchanged.

If a required service is unavailable, a step fails, or the workflow is interrupted, the workflow reaches a defined cancelled state; the manager's previous account status, role and permissions remain unchanged.

The temporary restriction is always released when the workflow completes or is cancelled. It must not block the manager indefinitely.

Existing project assignments remain unchanged unless an individual project reassignment has already completed successfully through UC-09.

The system must not report a cancelled or incomplete account-status change as completed.

A blocked or cancelled manager change is recorded as a security event; a completed change is audited, as required by FR-AU-11.

Postcondition: The account is created or updated, the manager-status workflow completes when no ACTIVE projects remain, or the workflow is cancelled with the account unchanged and the temporary restriction released.

Requirement traceability: FR-AU-03, FR-AU-04, FR-AU-05, FR-AU-06, FR-AU-09, FR-AU-10, FR-AU-11; BR-18, BR-20, BR-22.

UC-04 — Manage employee profiles

Primary actor: ADMIN

Purpose: Maintain employee profile information associated with employee accounts.

Preconditions:

ADMIN is authenticated.

The relevant employee account exists or is being created through the approved account workflow.

Main flow — employee creation:

ADMIN initiates creation of an employee account through the approved account-management workflow.

The system creates the employee account through the Identity functionality.

The system coordinates creation of the corresponding employee profile in Work Management.

The employee profile is associated with the employee account using the appropriate account identifier.

The system validates the account/profile relationship.

The resulting employee account and profile are made available according to their permitted status and permissions.

Main flow — employee profile update:

ADMIN opens employee management. The system displays the employee directory as a paginated list and supports searching the directory.

ADMIN selects an employee profile.

ADMIN enters or updates permitted profile information.

The system validates the information and account relationship.

The system saves the profile update.

The updated profile is displayed.

Employee deactivation and account coordination:

ADMIN initiates an employee account-status change through the approved account-management workflow.

Deactivating an employee also deactivates the linked Identity account, so that the employee can no longer log in. The employee profile and Identity account must be coordinated under FR-EM-02 and FR-EM-03.

The system must not create an invalid account/profile association.

Alternative and failure scenarios:

The account is not an eligible employee account: the system rejects an invalid employee-profile association.

Required profile information is invalid: the system reports validation errors.

The operation is attempted by a non-ADMIN user: access is denied.

A required cross-service operation fails: the system must reach a consistent, recoverable state under FR-EM-03. No usable half-created account may remain unnoticed, and employee deactivation must not be reported as complete until the linked Identity account is also deactivated.

Postcondition: The employee profile is created or updated through the coordinated workflow, or the operation fails without reporting an incomplete workflow as successful.

Requirement traceability: FR-EM-01, FR-EM-02, FR-EM-03, FR-EM-04, FR-EM-05, FR-EM-06; BR-16 and BR-17.

Open-item relationship: OI-10 remains applicable to unresolved employee deactivation and outstanding-work behavior. This use case does not invent a resolution for that open item.

UC-05 — Manage clients

Primary actor: ADMIN

Purpose: Maintain client records used by company projects.

Preconditions: ADMIN is authenticated.

Main flow:

ADMIN opens client management. The system displays clients in a paginated list and supports searching the client list.

ADMIN views existing clients.

ADMIN chooses to create or update a client.

ADMIN enters the required client information.

The system validates and saves the information.

The client record is displayed.

Alternative and failure scenarios:

Invalid or missing information: the system rejects the request.

A non-ADMIN user attempts to create or update a client: access is denied.

A MANAGER views a client associated with a project they manage: the information is read-only.

An EMPLOYEE views a project they belong to: the client name may be displayed read-only as specified in the requirements.

Postcondition: Client information is created or updated by ADMIN, or the request is rejected.

Requirement traceability: FR-CL-01 through FR-CL-05; relevant project-scoped client visibility rules.

UC-06 — Create a project

Primary actor: ADMIN

Purpose: Create a project for a client and assign an active manager.

Preconditions:

ADMIN is authenticated.

The selected client exists.

The selected manager is active and eligible for the assignment, with no pending account-status change (see UC-03, FR-AU-09).

Main flow:

ADMIN opens project management.

ADMIN selects the option to create a project.

ADMIN enters the project information, including its client, manager, dates, budget, and description as required.

The system validates the submitted information.

The system creates the project.

The project appears in the project list and becomes available within the relevant role permissions.

Alternative and failure scenarios:

The selected client does not exist: project creation is rejected.

The selected manager is inactive, ineligible or has a pending account-status change (see UC-03, FR-AU-09): project creation is rejected.

Dates or other required information are invalid: the system reports validation errors.

The user is not ADMIN: access is denied.

Postcondition: A valid project is created with its client and manager association.

Requirement traceability: FR-PR-01, FR-PR-02; BR-01, BR-04, BR-25.

UC-07 — View and filter projects

Primary actors: ADMIN, MANAGER, EMPLOYEE

Purpose: Allow users to view projects within their permitted scope.

Preconditions: The user is authenticated.

Main flow:

The user opens the project list.

The system determines the user's role and authorized project scope.

The system displays the projects the user is permitted to see.

The user applies available filters or pagination.

The system returns the matching results.

The user opens a permitted project detail view.

Role-specific behavior:

ADMIN can view company-wide project information.

MANAGER can view projects assigned to that manager.

EMPLOYEE can view projects to which that employee belongs.

EMPLOYEE may see the client name for a project they belong to, read-only.

Alternative and failure scenarios:

No matching projects: the system displays an empty state.

The user requests a project outside their scope: access is denied.

An invalid filter or pagination value is supplied: the system reports an appropriate validation error.

A requested page has no matching records: the system returns the appropriate empty result rather than exposing records outside the user's scope.

Postcondition: The user sees only authorized project information.

Requirement traceability: FR-PR-03, FR-PR-07; FR-CL-03, FR-CL-05; FR-FE-03, FR-FE-04; NFR-DAT-02 and relevant security requirements.

UC-08 — Manage project members

Primary actors: ADMIN, MANAGER

Purpose: Add or remove eligible employees from a project.

Preconditions:

The project exists.

The actor is ADMIN or the manager assigned to the project.

A user being added is an eligible employee.

Main flow:

The actor opens an authorized project.

The actor opens project member management.

The actor chooses to add or remove an employee.

The system validates the actor's authority and the employee's eligibility.

The system saves the membership change.

The updated project membership is displayed.

Alternative and failure scenarios:

A manager attempts to change members of a project outside their scope: access is denied.

The selected user is not an eligible employee: the operation is rejected.

The employee is already a member or is not a current member, as applicable: the system reports the condition and avoids an invalid change.

An employee attempts to manage project membership: access is denied.

Postcondition: Project membership is updated only through an authorized operation.

Requirement traceability: FR-PR-04; BR-16.

UC-09 — Update project information and manager assignment

Primary actor: ADMIN

Purpose: Allow ADMIN to update permitted project information, dates, or manager assignment.

Preconditions:

ADMIN is authenticated.

The project exists.

Main flow — project information and date updates:

ADMIN opens the project.

ADMIN selects the information to update.

ADMIN enters the new permitted values.

The system validates the changes against the approved business rules.

The system saves valid changes.

The updated project information is displayed.

Project-date validation:

The system checks the proposed project start and end dates against existing task deadlines.

If any existing task deadline would fall outside the proposed project date range, the system rejects the project-date change.

The system does not automatically adjust existing task deadlines to make the proposed project dates valid.

The existing project dates remain unchanged when the proposed change is rejected.

Main flow — project manager reassignment:

ADMIN opens a project and initiates manager reassignment.

ADMIN selects a replacement manager.

The system verifies that the replacement is a different, active MANAGER who is eligible for assignment.

The system performs the reassignment according to the approved project-manager reassignment requirements. Project membership and all existing task assignments remain unchanged.

Pending task reviews for the project transfer to the replacement manager.

Pending timesheet approvals for that project transfer to the replacement manager for that project only.

Historical task and timesheet review records retain the original reviewer and the original review timestamp.

The previous manager loses current access to the project, and the replacement manager receives the applicable project scope. Project membership and task assignees are not changed by the manager reassignment.

The updated project assignment is displayed. The reassignment audit record identifies the previous manager, the new manager, the ADMIN who performed the reassignment, and the timestamp.

The reassignment requirements apply to eligible projects, including ACTIVE and COMPLETED projects, as specified by the approved baseline.

Alternative and failure scenarios:

A proposed date change would place an existing task deadline outside the new project date range: the date change is rejected.

A proposed replacement manager is the current manager, inactive, has a pending account-status change (see UC-03, FR-AU-09), or is otherwise ineligible: reassignment is rejected.

A non-ADMIN attempts an ADMIN-only project update: access is denied.

A manager attempts to access the project after losing its assignment: access is denied under current permissions.

UQ-02 — Unresolved design question: unsuccessful or interrupted individual project reassignment.

Requirements v0.6 establishes the reassignment responsibilities and access changes but the failure-handling outcome for an unsuccessful individual project reassignment must be explicitly resolved before implementation.

This document does not assume that the previous manager automatically retains access, that the proposed manager automatically receives no access, or that a particular rollback or recovery strategy applies. Those outcomes must be decided through the design question recorded as UQ-02 in Section 8.

Postcondition: Permitted project information is updated, a valid manager reassignment completes, or the operation is rejected/handled according to the unresolved reassignment failure design.

Requirement traceability: FR-PR-08, FR-PR-09; BR-04, BR-05, BR-19, BR-23, BR-24, BR-25.

UC-10 — Reopen a completed project

Primary actors: ADMIN, assigned MANAGER

Purpose: Reopen a completed project when an authorized actor performs the permitted operation.

Preconditions:

The project exists and is completed.

The actor is ADMIN or the manager currently assigned to that project.

An active assigned MANAGER exists for the project, regardless of whether ADMIN or the assigned MANAGER initiates reopening.

Main flow:

The authorized actor opens the completed project.

The actor selects the reopen action.

The system validates the actor's authority and the project's current status.

The system verifies that the project has an active assigned MANAGER.

The system reopens the project.

The updated project status is displayed.

Alternative and failure scenarios:

An unrelated manager attempts to reopen the project: access is denied.

An employee attempts to reopen the project: access is denied.

No active assigned MANAGER exists: reopening is rejected.

The assigned manager has a pending account-status change (see UC-03, FR-AU-09): reopening is rejected.

The project is not completed: the operation is not applicable and is rejected or unavailable.

Postcondition: The project is reopened only by an authorized actor and only when an active assigned MANAGER exists.

Requirement traceability: FR-PR-05; BR-03, BR-21.

UQ-01 — The exact workflow and actor responsible for marking an ACTIVE project as COMPLETED must be confirmed if not defined elsewhere in Requirements v0.6. This use case does not invent that workflow; see UQ-01 in Section 8.

UC-11 — Create and assign tasks

Primary actor: MANAGER

Purpose: Create tasks within a managed project and assign them to eligible project employees.

Preconditions:

MANAGER is authenticated.

The project exists and is within the manager's scope.

The project is eligible to receive new tasks.

The selected assignee is a member of the project.

Main flow:

MANAGER opens an assigned project. MANAGER can use task-list filters for status, project, assignee and overdue state.

MANAGER selects task creation.

MANAGER enters the task information, including its title, description, deadline and assignee.

MANAGER selects an eligible project employee.

The system validates the task information, verifies that the deadline is a date-only value within the project's start and end dates (inclusive), checks project status, and verifies assignee membership.

The system creates the task.

The task appears in the project and in the assignee's task list.

Alternative and failure scenarios:

The manager does not manage the project: access is denied.

The selected employee is not a member of the project: assignment is rejected.

The project is completed: new task creation is rejected unless the project has first been reopened by an authorized user.

Invalid task information: the system reports validation errors.

Postcondition: A valid task is created and assigned to an eligible project employee.

Requirement traceability: FR-TK-01; BR-02, BR-03, BR-05, BR-06, BR-16.

Review gate: Final approval of this use case is conditional on the Task 3 task-state-machine review. The use case must be checked against the approved transition table; it does not independently define or approve task-state transitions.

UC-12 — Update an assigned task

Primary actor: EMPLOYEE

Purpose: Allow an employee to view their assigned tasks and update the progress of a task assigned to them.

Preconditions:

EMPLOYEE is authenticated.

The task exists.

The task is assigned to that employee.

Main flow:

EMPLOYEE opens the My Tasks area.

The system displays tasks assigned to the authenticated employee within the employee's permitted scope.

EMPLOYEE uses task-list pagination and filters to locate a task. Available filters include status, project, assignee and overdue state.

A task is overdue when its deadline has passed and its status is not COMPLETED. Overdue tasks are identified and shown in the employee's My Tasks list, with the overdue state available as a task-list filter.

EMPLOYEE selects an assigned task.

EMPLOYEE completes the work and submits the task for manager review. The submission moves the task to IN_REVIEW through an allowed transition.

The system validates the transition, task ownership and that the employee is permitted to submit the task for review.

The system saves the new status.

The updated task status is displayed.

Alternative and failure scenarios:

No tasks are assigned: the system displays an appropriate empty state.

The employee attempts to update another employee's task: access is denied.

The requested status transition is not allowed: the system rejects the update.

The task is not assigned to the current employee: access is denied.

The task has already been submitted for review: the employee cannot bypass the manager review process by directly approving it or marking it completed.

Invalid filter or pagination values are supplied: the system reports an appropriate validation error.

Postcondition: The employee sees their authorized task list and can update only their own assigned tasks through valid state transitions.

Requirement traceability: FR-TK-02, FR-TK-03, FR-TK-05, FR-TK-06, FR-TK-07; BR-08, BR-09, BR-10.

Review gate: Final approval of this use case is conditional on the Task 3 task-state-machine review. The use case must be checked against the approved transition table; it does not independently define or approve task-state transitions.

UC-13 — Review submitted work

Primary actor: MANAGER

Purpose: Review employee work submitted for manager review.

Preconditions:

MANAGER is authenticated.

The task belongs to a project managed by that manager.

The task has been submitted for review.

Main flow — view review queue:

MANAGER opens the review queue or relevant project.

The system displays submitted tasks within the manager's authorized project scope.

MANAGER uses task-list pagination and filters to locate a submitted task or another task in the managed project task list. Available filters include status, project, assignee and overdue state.

A task is overdue when its deadline has passed and its status is not COMPLETED. The manager can identify overdue tasks in the task lists for projects they manage, including through the overdue filter.

MANAGER selects a submitted task.

MANAGER reviews the submitted work.

Main flow — approve:

MANAGER chooses to approve the work.

The system validates the manager's authority and the task's current status.

The task is marked completed.

The updated task status is displayed.

Alternative flow — return for changes:

MANAGER chooses to return the task.

MANAGER provides written feedback.

The system validates the review action and required feedback.

The task returns to the in-progress state.

The employee can see the feedback and updated task status.

Failure scenarios:

A manager attempts to review a task outside their project scope: access is denied.

An employee attempts to approve or return a task: access is denied.

ADMIN attempts to approve or return a task: access is denied.

The task is not in the review state: the review operation is rejected.

Required return feedback is missing: the operation is rejected.

No submitted tasks are available within the manager's scope: the system displays an appropriate empty state.

Postcondition: The task is completed through manager approval or returned to in-progress with feedback.

Requirement traceability: FR-TK-02, FR-TK-04, FR-TK-06, FR-TK-07; BR-07, BR-09, BR-10, BR-24.

Task-state dependency: The complete allowed task-state transitions must be verified against the separately approved Task 3 state-machine definition. This use case does not independently establish additional transitions.

UC-14 — Submit a timesheet

Primary actor: EMPLOYEE

Purpose: Allow an employee to record and submit their own working hours.

Preconditions:

EMPLOYEE is authenticated.

The employee belongs to the relevant project.

The employee is submitting their own timesheet.

Main flow:

EMPLOYEE opens their personal timesheet history. The system displays only the employee's own entries and allows filtering by status and date range.

EMPLOYEE selects the relevant project and period.

EMPLOYEE enters each timesheet entry with the required work date, project, hours worked, and description, and may optionally associate a task that belongs to the selected project.

If an optional task is supplied, the system verifies that the task belongs to the selected project.

The system validates that the work date is not in the future, using the Africa/Addis_Ababa timezone to determine the current date.

The system validates that hours worked are greater than zero and no more than 24 for each entry.

The system validates the submitted information.

EMPLOYEE submits the timesheet.

The system records the entry with status SUBMITTED, ready for authorized review.

The submission status is displayed.

Alternative and failure scenarios:

The employee attempts to submit a timesheet for another employee: access is denied.

The employee does not belong to the selected project: the submission is rejected.

Invalid or missing information: the system reports validation errors.

The employee attempts to approve their own timesheet: access is denied.

Optional functionality — FR-TS-05:

Editing and resubmitting a rejected timesheet is an optional requirement. It is not treated as mandatory first-version acceptance behavior unless explicitly selected for implementation.

If selected, the permitted edit and resubmission behavior must follow FR-TS-05. This optional functionality does not change the mandatory requirement that an employee submits only their own timesheet.

Postcondition: The employee's timesheet is submitted for review, or the submission is rejected.

Requirement traceability — mandatory: FR-TS-01, FR-TS-02, FR-TS-06, FR-TS-07, FR-TS-08; BR-11, BR-12, BR-13.

Optional traceability: FR-TS-05 — editing and resubmitting rejected timesheets; not a mandatory acceptance criterion unless selected.

UC-15 — Review a timesheet

Primary actors: ADMIN, MANAGER

Purpose: Review submitted employee timesheets within the actor's authorized scope.

Preconditions:

The timesheet exists and has been submitted.

The actor is authenticated.

The actor has the appropriate review scope.

Main flow — approve:

The actor opens timesheet review.

The system displays timesheets within the actor's review scope.

The actor selects a submitted timesheet.

The actor reviews the information.

The actor approves the timesheet.

The system validates the actor's authority and timesheet status.

The system records the approval.

Alternative flow — reject:

The actor selects a submitted timesheet.

The actor reviews the information.

The actor chooses to reject it.

The actor supplies the required rejection reason.

The system validates the rejection.

The system records the rejection and reason.

Role-specific permissions:

ADMIN can review timesheets across the company.

MANAGER can review timesheets for projects managed by that manager.

EMPLOYEE cannot approve or reject timesheets.

Failure scenarios:

A manager attempts to review a timesheet outside their project scope: access is denied.

An employee attempts to review a timesheet: access is denied.

A rejection reason is missing: the rejection is rejected.

A timesheet is not in a reviewable status: the operation is rejected.

Postcondition: The timesheet is approved or rejected by an authorized reviewer.

Requirement traceability: FR-TS-02, FR-TS-03, FR-TS-04, FR-TS-07; BR-13.

UC-16 — View role-scoped dashboards and reports

Primary actors: ADMIN, MANAGER, EMPLOYEE

Purpose: Present relevant work information according to the user's role and authorized scope.

Preconditions: The user is authenticated.

Main flow:

The user opens the dashboard or reporting area.

The system identifies the user's role and access scope.

The system retrieves permitted information.

The system displays relevant summaries and records.

Role-specific behavior:

ADMIN sees company-wide summaries and reports.

MANAGER sees the project dashboard for managed projects, including all four required metrics: total tasks, tasks per status, percent complete, and number of overdue tasks.

EMPLOYEE sees personal work information, including their assigned tasks and timesheet-related information.

Alternative and failure scenarios:

No data is available: the system displays an appropriate empty state.

The requested data is outside the user's scope: access is denied or the data is excluded.

A service is unavailable: the application displays an appropriate error state.

Postcondition: The user sees permitted dashboard or report information only.

Requirement traceability — mandatory: FR-RP-01, FR-RP-02, FR-RP-03, FR-RP-05; FR-PR-06.

Optional traceability: FR-RP-04 is optional and is not treated as a mandatory acceptance criterion unless selected for implementation.

UC-17 — Ask the AI assistant a question

Primary actors: ADMIN, MANAGER, EMPLOYEE

Purpose: Allow users to ask questions about application information within their permissions.

Preconditions:

The user is authenticated.

Main flow:

The user opens the AI assistant.

The user enters a question.

The application sends the question with the authenticated user's identity context.

The AI service determines which supported application tools are relevant.

The tools retrieve information from the Work Management application through authorized operations.

The AI service prepares an answer based on the retrieved data.

The answer is returned to the user.

The interface identifies the tools used for the response.

Examples of supported question categories:

Project progress summary.

Overdue tasks.

Tasks grouped by status.

Timesheet summary for a period.

Optional functionality — FR-AI-08: weekly AI progress reports may be generated when this optional requirement is selected for the first version. This functionality is not a mandatory acceptance criterion unless selected.

Role-specific scope:

ADMIN may ask about company-wide information within ADMIN permissions.

MANAGER may ask about assigned projects and their permitted project data.

EMPLOYEE may ask about their own tasks, timesheets, and personal work summaries.

Alternative and failure scenarios:

The user asks about information outside their permissions: the request must not reveal that information.

The relevant data cannot be retrieved: the assistant reports that it could not obtain the information rather than fabricating an answer.

Ollama or the model is unavailable: the application returns a controlled service-unavailable response.

A tool call times out: the assistant handles the failure gracefully.

The user asks a question that cannot be answered by supported tools: the assistant explains the limitation rather than inventing data.

Postcondition: The user receives an answer grounded in authorized application data, or an appropriate error/limitation message.

Requirement traceability — mandatory: FR-AI-01, FR-AI-02, FR-AI-03, FR-AI-04, FR-AI-05, FR-AI-06, FR-AI-07; BR-14.

Optional traceability: FR-AI-08 is optional. It must not be treated as a mandatory acceptance criterion unless selected for implementation.

UC-18 — View AI response and supporting information

Primary actors: ADMIN, MANAGER, EMPLOYEE

Purpose: Present AI answers in a way that helps users understand the result and its source.

Preconditions: The user has submitted a question and an AI response or controlled error is available.

Main flow:

The application displays the AI response.

In at least one successful data-backed demonstration, the interface displays all of the following together, as required by FR-AI-05:

A natural-language explanation of the retrieved result.

A table containing relevant retrieved application data.

A clickable link to a real application entity represented in the retrieved data.

The interface also displays the actual tools used for each response, including when the response is an error or explains a limitation.

The user reviews the answer and its supporting information.

Alternative and failure scenarios:

No data was found: the assistant communicates that no matching data was available.

The answer cannot be generated: the interface displays a controlled error.

A stored AI conversation contains information the user is no longer authorized to access: that information must not be displayed.

The stored conversation is reopened after the user's project access changes: the system rechecks current permissions before displaying protected information.

Postcondition: The user sees an answer and supporting information that remains within their current access permissions.

Requirement traceability: FR-AI-05, FR-AI-06, FR-AI-07, FR-AI-09; BR-14.

UC-19 — Enforce access restrictions

Primary actors: All authenticated roles

Purpose: Prevent users from accessing or modifying information outside their permissions.

Preconditions: A user attempts to access a protected operation or resource.

Main flow:

The user requests an operation or resource.

The system authenticates the request.

The backend evaluates the user's role, ownership, and relevant project scope.

The system permits the operation only if the user is authorized.

Otherwise, the system denies access.

Representative negative scenarios:

EMPLOYEE attempts to access another employee's task.

EMPLOYEE attempts to approve their own timesheet.

MANAGER attempts to access a project they do not manage.

MANAGER attempts to review a timesheet outside their scope.

ADMIN attempts to approve or return a task.

A user attempts to access protected data without authentication.

A user attempts to use the AI assistant to obtain data outside their permissions.

A user attempts to reopen a stored AI conversation containing data they are no longer authorized to access.

Postcondition: Unauthorized operations are denied and protected data is not disclosed.

Requirement traceability: FR-AU-06, FR-AU-09, FR-AU-10, FR-AU-11; relevant security requirements NFR-SEC-02, NFR-SEC-03, NFR-SEC-06, NFR-SEC-07, NFR-SEC-08, NFR-SEC-09; BR-14, BR-15, BR-18, BR-20, BR-22, BR-23, BR-25.

UC-20 — Record business audit events and security logs

Primary actor: System capability

Purpose: Record required business audit events and structured security logs so that important application activity is traceable.

This use case describes recording behavior, not an audit-record viewing interface. OI-7 remains open.

Preconditions:

A user or system operation triggers an event covered by the approved audit requirements.

The relevant service is processing the operation.

Main flow — business audit records:

An authorized user performs a business operation covered by the audit requirements.

The service that owns the affected business data identifies the relevant business event and is responsible for auditing that data. Each service audits the business data it owns.

The service records the required audit information, including:

   - Actor.

   - Action performed.

   - Affected record or entity.

   - Timestamp.

   - Trace ID.

The audit record is persisted according to the approved service-level audit responsibility. Audit records must not contain passwords, JWTs, other secrets, or sensitive request bodies.

Where the requirements require the audit record to accompany a business change in the same database transaction, the business change and its audit record are committed within that transaction.

Cross-service audit coordination follows the approved recoverable coordination requirements.

Audit records remain append-only. Users, including ADMIN, cannot update or delete existing audit records.

The mandatory business events include:

Account activation and deactivation.

Role changes.

Project creation and manager assignment.

Project manager reassignment.

Task approval and return.

Timesheet approval and rejection. This list reflects FR-AUD-01; it does not replace the other audit-record requirements in FR-AUD-02 through FR-AUD-10.

Main flow — security logging:

The system encounters a security-relevant event.

The responsible service records the event using structured logging.

The log includes the applicable trace ID for correlation and records the required security-event categories: failed logins, relevant access-denied events, revoked-token rejections, and blocked business operations.

The log excludes credentials, passwords, JWTs, access tokens, refresh tokens, API keys, other secrets, and sensitive request bodies.

Alternative and failure scenarios:

A business operation requiring an audit record cannot satisfy its required audit persistence behavior: the operation must follow the approved transaction and coordination requirements.

A cross-service audit operation cannot complete immediately: the required recoverable coordination behavior applies.

A security event occurs: the system records the applicable event category using structured logging with traceId, without including credentials, passwords, JWTs, tokens, API keys, other secrets, or sensitive request bodies.

This use case does not invent an additional fail-open or fail-closed policy beyond the approved requirements.

Postcondition: Required business audit events and security events are recorded according to the approved audit and logging requirements.

Requirement traceability: FR-AUD-01 through FR-AUD-10; NFR-OBS-01.

Optional requirement: FR-AUD-11 is optional and is not a mandatory acceptance criterion unless selected for implementation.

Open-item relationship: OI-7 remains open. No audit-record viewing dashboard or user-facing audit-history interface is introduced by this use case.

6. Main business workflows

6.1 Project creation and task workflow

ADMIN creates the project and assigns an active manager.

ADMIN or the authorized project manager adds eligible employees to the project.

MANAGER creates tasks within the project.

MANAGER assigns tasks to project members.

EMPLOYEE views assigned tasks in My Tasks and uses available pagination or filters where applicable.

EMPLOYEE updates the assigned task's progress.

EMPLOYEE submits completed work for review.

MANAGER views the review queue and reviews the submitted work.

MANAGER approves the task or returns it with written feedback.

If returned, the employee continues work and submits it again through the permitted task workflow.

6.2 Timesheet workflow

EMPLOYEE records working hours for a project they belong to.

EMPLOYEE submits their timesheet.

MANAGER reviews timesheets for managed projects, or ADMIN reviews company-wide timesheets.

The authorized reviewer approves or rejects the timesheet.

A rejection must include a reason.

Editing and resubmission of rejected timesheets remains optional under FR-TS-05.

6.3 Manager account-status workflow

ADMIN initiates the applicable manager account-status change.

The system temporarily restricts the manager from receiving new project responsibilities.

The system identifies the manager's existing ACTIVE projects.

If any remain, ADMIN is informed which projects require reassignment.

If any remain, the workflow is cancelled, the account is unchanged and the temporary restriction is released.

ADMIN reassigns those projects through UC-09 and then starts a new account-status request.

If no ACTIVE projects remain, the change completes.

If the required service is unavailable or the workflow is interrupted, the account-status workflow is cancelled, the manager's account status or role remains unchanged, and the temporary restriction is released.

6.4 Project manager reassignment workflow

ADMIN selects a project for reassignment.

ADMIN selects a different active MANAGER.

The system validates the replacement manager's eligibility.

The project is reassigned according to the approved requirements.

Pending task reviews transfer to the replacement manager.

Pending timesheet approvals transfer for that project only.

Historical review records retain their original reviewer and timestamp.

The previous manager loses current project access, and the replacement manager receives the applicable project scope.

The failure-handling outcome for an unsuccessful individual project reassignment remains a separate design question in Section 8.

6.5 AI assistant workflow

The authenticated user asks a question.

The AI service receives the caller's identity context.

The AI service selects a supported tool.

The tool retrieves actual application data through authorized operations.

The AI service generates a response from the retrieved data.

The application displays the answer and the actual tools used.

A successful data-backed response can display a natural-language explanation, a table of retrieved data, and a clickable real entity link together.

Access is checked against the user's current permissions when stored conversation content is retrieved.

7. Requirement traceability

This section maps user-facing requirements to their related use cases. The identifiers refer to the approved Requirements v0.6 baseline.

7.1 Functional requirement mapping

Use case

Functional requirements

Notes

UC-01

FR-AU-01, FR-AU-02, FR-AU-03, FR-AU-06, FR-AU-08

Authentication and login

UC-02

FR-FE-01

Logout and protected application experience

UC-03

FR-AU-03, FR-AU-04, FR-AU-05, FR-AU-06, FR-AU-09, FR-AU-10, FR-AU-11

Account and manager-status workflow

UC-04

FR-EM-01, FR-EM-02, FR-EM-03, FR-EM-04, FR-EM-05, FR-EM-06

Employee profiles and account coordination

UC-05

FR-CL-01 through FR-CL-05

Client management and visibility

UC-06

FR-PR-01, FR-PR-02

Project creation

UC-07

FR-PR-03, FR-PR-07; FR-CL-03, FR-CL-05; FR-FE-03, FR-FE-04

Project listing, visibility, pagination/filtering

UC-08

FR-PR-04

Project membership

UC-09

FR-PR-08, FR-PR-09

Project updates, date validation, manager reassignment

UC-10

FR-PR-05

Project reopening

UC-11

FR-TK-01

Task creation and assignment

UC-12

FR-TK-02, FR-TK-03, FR-TK-05, FR-TK-06, FR-TK-07

Employee task updates, My Tasks and task-list behavior

UC-13

FR-TK-02, FR-TK-04, FR-TK-06, FR-TK-07

Manager review and review-queue behavior

UC-14

FR-TS-01, FR-TS-02, FR-TS-06, FR-TS-07, FR-TS-08

Timesheet submission; optional FR-TS-05 separated below

UC-15

FR-TS-02, FR-TS-03, FR-TS-04, FR-TS-07

Timesheet review

UC-16

FR-RP-01, FR-RP-02, FR-RP-03, FR-RP-05; FR-PR-06

Dashboards and reports; optional FR-RP-04 separated below

UC-17

FR-AI-01 through FR-AI-07

AI tool calling, authorized data retrieval and responses

UC-18

FR-AI-05, FR-AI-06, FR-AI-07, FR-AI-09

Response presentation, tools used and stored-conversation authorization

UC-19

FR-AU-06, FR-AU-09, FR-AU-10, FR-AU-11; FR-FE-06

Current access restrictions, backend-enforced permissions and manager-change security

UC-20

FR-AUD-01 through FR-AUD-10

Business audit records and structured security logging

7.2 Business-rule mapping

Use case

Business rules

UC-03

BR-18, BR-20, BR-22

UC-04

BR-16, BR-17

UC-06

BR-01, BR-04, BR-25

UC-08

BR-16

UC-09

BR-04, BR-05, BR-19, BR-23, BR-24, BR-25

UC-10

BR-03, BR-21

UC-11

BR-02, BR-03, BR-05, BR-06, BR-16

UC-12

BR-08, BR-09, BR-10

UC-13

BR-07, BR-09, BR-10, BR-24

UC-14

BR-11, BR-12, BR-13

UC-15

BR-13

UC-17

BR-14

UC-18

BR-14

UC-19

BR-14, BR-15, BR-18, BR-20, BR-22, BR-23, BR-25

7.3 Optional requirements

The following requirements are optional in the approved baseline. They must not become mandatory acceptance criteria merely because they appear in a use case.

Requirement

Related use case

Treatment

FR-TS-05

UC-14

Optional editing and resubmission of rejected timesheets

FR-RP-04

UC-16

Optional reporting functionality

FR-AI-08

UC-17

Optional AI functionality

FR-AUD-11

UC-20

Optional database-level append-only enforcement

Whether an optional feature is selected for the first version must be recorded separately from whether it is required by the approved baseline.

7.4 Technical and cross-cutting requirements

Not every requirement represents a human user's goal. Architectural, integration, operational, testing, security, delivery and other cross-cutting requirements must be traced to the relevant services, components, integrations, tests and delivery evidence rather than forced into unrelated use cases.

The following functional requirements require system-level or cross-cutting traceability in the companion document docs/spec-traceability.md:

FR-AU-07 — Seeded demonstration users, one per role.

FR-FE-02 — Role-appropriate frontend screens across the account, employee, client, project, task, timesheet, dashboard and AI areas. The related user-facing screens are described in the relevant use cases.

FR-FE-05 — All frontend API calls pass through the Gateway and use the configured API base URL.

FR-FE-06 — Backend permission enforcement. This is also linked to UC-19; hiding a frontend control is never the only authorization protection.

The companion traceability document must also map every non-functional requirement in the approved Requirements v0.6 baseline:

NFR-ARC-01 to NFR-ARC-03 — Microservice architecture and service communication.

NFR-DAT-01 to NFR-DAT-02 — Database ownership, persistence and data-access requirements.

NFR-SEC-01 to NFR-SEC-09 — Authentication, authorization, token revocation, CORS, secret handling and security controls.

NFR-API-01 to NFR-API-02 — DTO validation, structured error handling, OpenAPI and Postman documentation.

NFR-OBS-01 to NFR-OBS-02 — Distributed tracing, trace-correlated logs, health and metrics.

NFR-TST-01 to NFR-TST-02 — Unit and integration testing, CI execution and deterministic time-dependent tests.

NFR-RES-01 — Core application resilience when the AI model is unavailable.

NFR-DEL-01 to NFR-DEL-04 — Containerization, Compose, secrets and GitHub Actions delivery.

NFR-DOC-01 — README, deployment documentation and Jaeger trace evidence.

NFR-PRC-01 — Incremental Git history.

NFR-PRF-01 — Paginated-list performance target and its verification evidence.

The absence of an architectural or non-functional requirement from an individual use case does not mean that the requirement is excluded from the project.

8. Open questions and unresolved situations

The following items must remain open until confirmed against the requirements or explicitly decided in an approved design task.

Reference

Question or unresolved situation

Handling in this document

OI-1

The official university submission deadline is unconfirmed. The 2027-01-05 date is the author's personal target, not a confirmed university deadline.

Remain open until the instructor confirms the official submission and final-demo deadline. Do not treat the personal target as the official deadline.

OI-7

Who may view audit records, and how should they be viewed (API, UI screen, or database only)? Requirements v0.6 states that no audit screen is required in this version.

Remain open. The use cases specify audit recording only and do not introduce an audit-viewing interface.

OI-10

What should happen when an EMPLOYEE is deactivated while they have open tasks, project memberships, or unreviewed timesheets? BR-17 specifies linked Identity-account deactivation/login prevention but does not define the handling of those work records.

Remain open. Do not invent task reassignment, membership removal, timesheet disposition, or record-retention behavior.

OI-11

What are the JWT-revocation synchronization parameters and scope: the synchronization interval, the staleness limit after which protected requests fail closed (consistent with the 30-second revocation guarantee), and which endpoints count as protected? Login and health checks are expected to remain available.

Remain open with the JWT validation architecture decision. NFR-SEC-07 to NFR-SEC-09 establish the 30-second guarantee, fail-closed behavior and initial synchronization, but do not settle the concrete synchronization interval, staleness threshold, or protected-endpoint scope.

OI-12

What are the remaining manager-change workflow details: how long may the temporary restriction last before automatic recovery, what does ADMIN see while a change is pending, and what is the outcome when a service is unreachable? The expected outcome is cancellation with the account unchanged.

Remain open. Preserve the settled FR-AU-09/FR-AU-10 cancellation and unchanged-account requirements; do not invent the timeout, ADMIN pending-state presentation, or additional recovery behavior.

Review gate

Are the UC-12 and UC-13 task-update and manager-review flows consistent with the separately approved Task 3 state-machine definition?

Final approval of UC-12 and UC-13 remains conditional on the Task 3 state-machine review. This is a document review gate, not a new business requirement.

UQ-01

Which actor and exact workflow mark an ACTIVE project as COMPLETED?

Not defined by UC-10 or otherwise settled in Requirements v0.6. Keep open; do not invent the completion actor or workflow.

UQ-02

What should happen if an individual project-manager reassignment fails or is interrupted?

Resolve failure-handling and recovery before implementation. Do not assume which manager retains access or receives responsibility. This is separate from OI-12, which concerns the manager account-status workflow.

UQ-03

Is optional FR-TS-05 editing and resubmission of rejected timesheets selected for the first version?

Keep FR-TS-05 optional unless explicitly selected; do not treat it as mandatory by default.

The UQ labels are documentation tracking labels only; they do not change the OI identifiers in Requirements v0.6. UQ-01 concerns the unresolved actor/workflow for marking an ACTIVE project COMPLETED. UQ-02 concerns failure of an individual project-manager reassignment in UC-09. OI-12 remains associated with the manager account-status workflow in UC-03. They are separate issues.

9. Scope exclusions

The use cases do not add the following features to the first version:

Payroll.

Recruitment.

Chat or messaging between users.

Biometric attendance.

Payment processing.

Inventory management.

Client subscriptions or billing.

Client portal.

Email or SMS notifications.

Task attachments.

PDF or Excel export.

Automatic employee activity tracking.

A mobile application.

These exclusions preserve the agreed first-version scope.

---

10. Proposed use cases and rules — NOT APPROVED, not part of the v0.6 baseline

Proposed start step (UC-12): EMPLOYEE starts an assigned TODO task, which moves it to IN_PROGRESS. Starting and submitting require an ACTIVE project.

Proposed UC-21, mark a project completed (BR-26, FR-PR-10, resolves UQ-01): the assigned MANAGER or ADMIN completes an ACTIVE project. Every task must be COMPLETED; a project with no tasks qualifies. Any other user is denied, and an unfinished task blocks completion.

Proposed change to UC-08 (BR-27): a member with TODO, IN_PROGRESS or IN_REVIEW tasks cannot be removed. IN_REVIEW tasks are approved or returned first. COMPLETED tasks keep their assignee.

Proposed change to UC-11 (BR-28): the project MANAGER reassigns a TODO or IN_PROGRESS task to another active EMPLOYEE member. It becomes TODO, and the history is kept and audited.

Proposed change to UC-04 (BR-29, task part of OI-10 only): deactivation ends access but keeps tasks, history and memberships. The MANAGER reassigns the tasks. Pending timesheets remain open.

Revision summary — v1.2 to v1.3

Section 6.3 now follows the cancel-and-restart sequence in UC-03. UC-14 names the SUBMITTED status. UC-06, UC-09 and UC-10 refer to the manager restriction. All proposals, including UC-21, moved to Section 10.

Revision summary — v1.1 to v1.2

Removed two UC-17 preconditions that contradicted its own failure scenarios.

Removed a repeated sentence in UC-20, a repeated sentence in Section 8 and a repeated status line.

Added the proposed rules BR-26 to BR-29 (UC-04, UC-08, UC-11, new UC-21) and the missing start step in UC-12. None of these is approved; Requirements v0.6 remains the baseline, and UQ-01 and OI-10 stay open until approval.

Revision summary — v1.0 to v1.1

Corrected the document title, metadata, header and footer to identify Use Cases v1.1 consistently.

Restored the explicit UQ-01 question about which actor and workflow mark an ACTIVE project as COMPLETED, and restored UQ-02 for failed or interrupted individual project-manager reassignment.

Retained UQ-03 for the unresolved decision on whether optional FR-TS-05 editing and resubmission is selected for the first version.

Completed UC-09 by stating that project membership and task assignments remain unchanged during manager reassignment, and by specifying the required audit details: previous manager, new manager, acting ADMIN and timestamp.

Completed employee and client list coverage with explicit pagination and search behavior under FR-EM-05 and FR-CL-04.

Completed FR-PR-06 coverage by naming all four project dashboard metrics: total tasks, tasks per status, percent complete and number of overdue tasks.

Clarified in UC-12 that an employee submits completed work to IN_REVIEW and explicitly listed task filters: status, project, assignee and overdue.

Clarified in UC-14 that employees can view their own timesheet history and filter it by status and date range.

Clarified in UC-03 that the temporary manager restriction does not deactivate the account, change the role or remove existing project access.

Completed UC-20 by explicitly prohibiting secrets and sensitive request bodies in audit records and listing failed logins, relevant access-denied events, revoked-token rejections and blocked business operations as security-log categories.

Supplied docs/spec-traceability.md as a separate draft for independent review; it is not represented as approved.

Preserved the approved Requirements v0.6 baseline, all existing open items, optional requirement status, and the Task 3 approval gate for UC-12 and UC-13.









Status: DRAFT — NOT APPROVED (INDEPENDENT REVIEW PENDING). The targeted corrections requested in the independent review have been applied. The companion docs/spec-traceability.md is maintained separately and is not included in this repository's initial foundation commit. Final approval of UC-12 and UC-13 remains conditional on the Task 3 state-machine review. This document is not approved.

EthioWork AI — Use Cases v1.3 | DRAFT — NOT APPROVED (INDEPENDENT REVIEW PENDING)    •    Page 

