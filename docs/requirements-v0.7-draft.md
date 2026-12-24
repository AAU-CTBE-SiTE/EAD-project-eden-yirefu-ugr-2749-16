EthioWork AI: Requirements



Project

EthioWork AI, an AI-powered outsourcing and workforce management platform

Document status

DRAFT v0.7, NOT APPROVED. Text up to section 9 is the approved v0.6 (2026-12-21); section 10 holds proposed changes.

Last updated

2026-12-21

Author's target completion

2027-01-05 (personal target)

Official university deadline

NOT YET CONFIRMED with the instructor (OI-1)

1. Purpose and scope

EthioWork AI helps an outsourcing company manage its employees, clients, projects, tasks, working hours and progress reporting in one platform. An AI assistant answers questions using the application's real data.

It is built as a Spring Boot microservices system with a React client, following the Addis Ababa University EAD Final Capstone Project Specification (referred to below as "the spec").

This document states what the system must do and how well. It does not decide how (architecture, database, token validation approach); those decisions belong to later phases (see section 8).

2. Conventions

ID format: FR-<module>-<nn> for functional requirements, BR-<nn> for business rules, NFR-<area>-<nn> for non-functional requirements, OI-<n> for open items.

Priority: M = mandatory (required by the spec or needed for the demo). S = optional (first to be cut if time runs short). No mandatory EAD requirement may be removed to meet the target date.

Modules: AU = authentication and accounts, EM = employees, CL = clients, PR = projects, TK = tasks, TS = timesheets, RP = reports and dashboards, AI = AI assistant, FE = frontend, AUD = audit.

Terms: a user account is a login in the Identity service. An employee profile is a record in the Work Management service. Only EMPLOYEE accounts have employee profiles. ADMIN and MANAGER accounts do not.

PENDING marks a requirement that depends on an unresolved open item. Currently none.

3. Roles: who can do what

The system has exactly three roles. Each user has exactly one role. The table is a requirement-level summary. The detailed permission matrix and task state machine are produced in Phase 0, Tasks 3 and 4.

Capability

ADMIN

MANAGER

EMPLOYEE

User accounts (create, update, deactivate; change role between ADMIN and MANAGER only)

Yes

No

No

Employee profiles

Create, update, deactivate, view all

View employees who are members of projects they manage

View own profile

Clients

Create, update, view all

View clients of projects they manage (read-only)

No client management. Sees only the client name of a project they belong to (read-only)

Projects: create

Yes. Selects the client and assigns the manager

No

No

Projects: view and manage

View all

View and manage projects assigned to them

View projects they belong to (read-only)

Projects: modify start and end dates

Yes

No

No

Projects: reassign to another active MANAGER

Yes (ACTIVE or COMPLETED projects)

No

No

Projects: reopen a COMPLETED project

Yes

Yes, only for projects they manage

No

Project membership (EMPLOYEE accounts only)

Add and remove on any project

Add and remove on projects they manage

No

Tasks: create and assign

No

Yes, in projects they manage, to EMPLOYEE members

No

Tasks: update progress

No

No (review only)

Own assigned tasks only

Tasks: approve (COMPLETED) or return

No

Yes, only the project's manager

No. Can only submit for review

Tasks: view

All

Tasks of projects they manage

Own assigned tasks

Timesheets: submit

No

No

Yes, own, for projects they belong to

Timesheets: approve or reject

Any timesheet in the company

Only for projects they manage

No

Dashboards and reports (on screen)

Company-wide

Projects they manage

Own personal work summary

AI assistant

Yes, company-wide data

Yes, data of projects they manage

Yes, own tasks, timesheets and work summaries only

4. Functional requirements

4.1 Authentication and accounts (AU)

ID

Requirement

Pri

FR-AU-01

A user logs in with email and password and receives a stateless JWT access token.

M

FR-AU-02

Passwords are stored hashed with BCrypt, never in plain text.

M

FR-AU-03

Each user has exactly one role: ADMIN, MANAGER or EMPLOYEE.

M

FR-AU-04

There is no public registration. Only ADMIN creates user accounts.

M

FR-AU-05

ADMIN can update a user's details and activate or deactivate an account. ADMIN can change a user's role only between ADMIN and MANAGER. Direct conversion between EMPLOYEE and ADMIN or MANAGER is not supported in version 1 (BR-18). Role changes are audited (FR-AUD-01) and must not leave the previous role's permissions active (NFR-SEC-06).

M

FR-AU-06

A deactivated user cannot log in, and previously issued tokens for that user stop granting access (NFR-SEC-07).

M

FR-AU-07

Test users, one per role, are seeded for demonstration.

M

FR-AU-08

Failed login returns a clear, structured error without revealing whether the email exists.

M

FR-AU-09

Manager change workflow. Deactivating a MANAGER or changing a MANAGER to ADMIN runs a recoverable workflow. (a) From the moment the change is requested, and while the workflow is pending, no new project assignment, reassignment or reopening may assign a project to this manager or otherwise give this manager responsibility for a project. ADMIN can still reassign existing projects away from this manager. (b) Only then are the manager's ACTIVE projects checked. (c) If there are none, the change is completed. If there are any, the change is cancelled, the account is left unchanged, and ADMIN is told which ACTIVE projects must be reassigned first (BR-20). While the workflow is pending, the temporary restriction in (a) blocks only new assignments, reassignments and reopenings that would give that manager responsibility for a project. It does not automatically deactivate the account or remove existing project access. If the workflow is cancelled, the manager's previous account status, role and permissions remain unchanged. If it is completed, the requested change takes effect and token revocation follows NFR-SEC-07.

M

FR-AU-10

The manager change workflow does not assume a shared database transaction between services. If a step fails, a service is unreachable, or the workflow is interrupted, it must still end in a defined state, either completed or cancelled. The temporary restriction in FR-AU-09(a) is always released, so a manager is never blocked indefinitely. The coordination mechanism is a Phase 2 design decision (OI-12).

M

FR-AU-11

A blocked or cancelled manager change is recorded as a security event (FR-AUD-09). A completed change is audited (FR-AUD-01).

M

4.2 Employees (EM)

ID

Requirement

Pri

FR-EM-01

ADMIN creates a new employee through one workflow that creates both the Identity account (role EMPLOYEE) and the Work Management employee profile, linked by the user ID.

M

FR-EM-02

The Identity and Work Management services coordinate through service APIs. The design must not assume a shared database transaction.

M

FR-EM-03

If part of the workflow fails, the system must end in a consistent, recoverable state. No usable half-created account may remain unnoticed. The mechanism is a Phase 2 design decision.

M

FR-EM-04

ADMIN updates employee details (name, position, contact) and can deactivate an employee. Deactivating an employee must also deactivate the linked Identity account, so that the user can no longer log in. The same coordination rules as FR-EM-02 and FR-EM-03 apply.

M

FR-EM-05

The employee list is paginated and searchable.

M

FR-EM-06

Only EMPLOYEE accounts have employee profiles. Creating ADMIN or MANAGER accounts uses user-account management (FR-AU-04) and creates no employee profile.

M

4.3 Clients (CL)

ID

Requirement

Pri

FR-CL-01

Only ADMIN creates and updates clients (name, contact details, status).

M

FR-CL-02

ADMIN views all clients and the projects of each client.

M

FR-CL-03

MANAGER can view (read-only) only clients associated with projects they manage.

M

FR-CL-04

The client list is paginated and searchable.

M

FR-CL-05

EMPLOYEE can see, read-only, the client name associated with a project they belong to. EMPLOYEE cannot access client management or any unrelated client information.

M

4.4 Projects (PR)

ID

Requirement

Pri

FR-PR-01

Only ADMIN creates projects. ADMIN selects the client, assigns an active MANAGER (BR-25), and sets start and end dates, a budget and a description.

M

FR-PR-02

Every project has a valid client and an assigned manager (BR-01).

M

FR-PR-03

ADMIN views all projects. MANAGER views and manages only projects assigned to them. EMPLOYEE views only projects they belong to.

M

FR-PR-04

The project's MANAGER (or ADMIN) adds and removes project members. Only EMPLOYEE accounts can be project members. A MANAGER is linked to a project as its manager, not as a member.

M

FR-PR-05

A project has a status of ACTIVE or COMPLETED. ADMIN or the project's MANAGER can reopen a COMPLETED project. Reopening requires the project's assigned manager to be an active MANAGER (BR-21).

M

FR-PR-06

A project dashboard shows total tasks, tasks per status, percent complete and number of overdue tasks.

M

FR-PR-07

The project list is paginated and filterable (status, client, manager).

M

FR-PR-08

Only ADMIN can modify a project's start and end dates. Dates are date-only values. A change is rejected if it would leave any existing task deadline outside the new range (BR-19).

M

FR-PR-09

Only ADMIN can reassign a project's manager to a different, active MANAGER, for both ACTIVE and COMPLETED projects. The new manager receives access, the previous manager loses current access, and the reassignment is audited (BR-23, BR-24).

M

4.5 Tasks (TK)

ID

Requirement

Pri

FR-TK-01

A MANAGER creates tasks (title, description, deadline, assignee) in projects they manage. The assignee must be an EMPLOYEE who is a member of that project.

M

FR-TK-02

A task has a status: TODO, IN_PROGRESS, IN_REVIEW or COMPLETED. The backend rejects invalid transitions. The exact transition table is defined in Phase 0, Task 3.

M

FR-TK-03

An EMPLOYEE can move only their own assigned tasks, and can submit a task for review (IN_REVIEW).

M

FR-TK-04

Only the project's MANAGER approves a task in review (COMPLETED) or returns it to IN_PROGRESS with required written feedback. ADMIN cannot approve, return, or modify task progress.

M

FR-TK-05

An EMPLOYEE has a "My Tasks" view.

M

FR-TK-06

Task lists are paginated and filterable by status, project, assignee and overdue.

M

FR-TK-07

A task is shown as overdue when its deadline has passed and it is not COMPLETED.

M

4.6 Timesheets (TS)

ID

Requirement

Pri

FR-TS-01

An EMPLOYEE submits a timesheet entry: date, project, hours, description, and optionally a task.

M

FR-TS-02

A timesheet entry has a status: SUBMITTED, APPROVED or REJECTED.

M

FR-TS-03

The project's MANAGER approves or rejects entries for projects they manage. ADMIN approves or rejects any entry in the company.

M

FR-TS-04

A rejection requires a written reason.

M

FR-TS-05

An EMPLOYEE can edit and resubmit a REJECTED entry.

S

FR-TS-06

An EMPLOYEE views their own timesheet history, filterable by status and date range.

M

FR-TS-07

Timesheet lists are paginated.

M

FR-TS-08

Only EMPLOYEE accounts submit timesheets in the first version. ADMIN and MANAGER cannot submit timesheets.

M

4.7 Reports and dashboards (RP)

ID

Requirement

Pri

FR-RP-01

ADMIN sees company-wide totals (employees, projects, active clients, task statistics) on screen.

M

FR-RP-02

MANAGER sees progress of the projects they manage on screen.

M

FR-RP-03

EMPLOYEE sees a personal work summary (own tasks by status, own approved and pending hours).

M

FR-RP-04

A weekly summary per project (completed, pending and overdue tasks, approved hours), on screen.

S

FR-RP-05

Reports are on-screen only. There is no PDF or Excel export.

M

4.8 AI business assistant (AI)

ID

Requirement

Pri

FR-AI-01

A user asks questions in plain language from a dedicated assistant screen.

M

FR-AI-02

Answers are grounded in real data retrieved through tools from the application's services. The assistant must not invent figures.

M

FR-AI-03

Tool calls run with the logged-in user's identity, so the assistant sees only what that user may see (BR-14).

M

FR-AI-04

Initial tools: project progress summary, overdue tasks, tasks by status, timesheet summary for a period.

M

FR-AI-05

A response shows text plus a table and a link to the real entity. The tools used by the assistant are displayed in the frontend UI for each response, not only recorded in backend logs.

M

FR-AI-06

ADMIN may ask about company-wide data. MANAGER about projects they manage. EMPLOYEE about their own tasks, timesheets and personal work summaries only, with no project-wide or other employees' information.

M

FR-AI-07

If the AI model is slow or unavailable, the user sees a clear error and the rest of the application keeps working.

M

FR-AI-08

The AI can produce a weekly progress report using the same authorized tools.

S

FR-AI-09

Previously stored AI conversations must not bypass current authorization. When a stored conversation is shown, the user's current permissions are re-checked. Content derived from data the user can no longer access (for example, a manager who lost access to a project) must not be shown.

M

4.9 Frontend (FE)

ID

Requirement

Pri

FR-FE-01

Login and logout, protected routes, and a UI that adapts to the user's role.

M

FR-FE-02

ADMIN has user-account management screens and employee directory screens. Role-appropriate screens also exist for clients (ADMIN), projects, tasks, timesheets, dashboards, and the AI assistant.

M

FR-FE-03

The main workflow runs end to end: create, change state, paginated and filterable list, detail view.

M

FR-FE-04

Loading, empty and error states, with the backend's error messages shown.

M

FR-FE-05

All API calls go through the Gateway, with the base URL from an environment variable.

M

FR-FE-06

Hiding a button is never the only protection. The backend enforces every permission (NFR-SEC-03).

M

4.10 Audit (AUD)

ID

Requirement

Pri

FR-AUD-01

The system records an audit record for important administrative and business actions. At minimum: account activation and deactivation, role changes, project creation and manager assignment, project manager reassignment, task approval and return, and timesheet approval and rejection.

M

FR-AUD-02

Each audit record identifies the actor (who did it), the action, the affected record, the timestamp and the traceId, and may include optional non-sensitive details. Audit records must not contain secrets or sensitive request bodies.

M

FR-AUD-03

Audit records never contain passwords, JWTs or other secrets.

M

FR-AUD-04

Each service records audit entries for actions that involve the data it owns (for example, Identity for accounts and roles, Work Management for projects, tasks and timesheets). How audit records are viewed is open (OI-7).

M

FR-AUD-05

Audit records are append-only through the application.

M

FR-AUD-06

No user, including ADMIN, can update or delete audit records through the application.

M

FR-AUD-07

A business action and its local audit record are committed in the same database transaction.

M

FR-AUD-08

For operations that span services, no shared transaction is assumed. Recoverable coordination is used (see FR-EM-03 and FR-AU-10).

M

FR-AUD-09

Security events are written to structured application logs that include the traceId. They include failed logins, relevant access-denied events, revoked-token rejections and blocked business operations.

M

FR-AUD-10

Passwords, JWTs, tokens, secrets and sensitive request bodies are never written to logs.

M

FR-AUD-11

Database-level append-only enforcement is considered after the database decision.

S

5. Business rules

ID

Rule

BR-01

A project must have a valid client and an assigned manager. An ACTIVE project must have an active MANAGER as its assigned manager. A COMPLETED project may retain a manager who is no longer active (BR-21).

BR-02

A task must belong to an existing project.

BR-03

A completed project accepts no new tasks unless reopened by ADMIN or the project's MANAGER.

BR-04

Project dates must be valid: the end date is not before the start date.

BR-05

A task deadline must be a valid date-only value (no time) and fall within its project's start and end dates, inclusive.

BR-06

A manager can assign tasks only to EMPLOYEE accounts who are members of the relevant project.

BR-07

A manager can manage and review only the projects assigned to them.

BR-08

An employee can update only tasks assigned to them.

BR-09

Employees cannot directly mark tasks COMPLETED. Approval by the project's manager is required.

BR-10

A task cannot become COMPLETED without passing through IN_REVIEW.

BR-11

An employee can submit timesheets only for projects they belong to.

BR-12

If a timesheet references a task, that task must belong to the selected project.

BR-13

A manager can review only timesheets for projects they manage. No one can approve their own timesheet (in this version this holds structurally, because only EMPLOYEE accounts submit and only ADMIN or MANAGER approve; the rule stays as a safeguard). Timesheet hours must be greater than 0 and at most 24 per entry. The timesheet date is a date-only value and cannot be in the future, where "today" is determined in the business timezone Africa/Addis_Ababa. There is no additional backdating restriction.

BR-14

AI tools enforce exactly the same authorization rules as the normal application APIs. The backend decides access, never the model.

BR-15

ADMIN does not perform employee task work and cannot approve, return or modify task progress. ADMIN can view and approve or reject timesheets across the company.

BR-16

Only EMPLOYEE accounts have employee profiles, can be project members, and can be task assignees. A MANAGER is linked to a project only as its manager.

BR-17

Deactivating an employee also deactivates the linked Identity account, so that the user can no longer log in.

BR-18

A user's role can be changed only between ADMIN and MANAGER. Changing between EMPLOYEE and ADMIN or MANAGER is not supported in version 1. It is deferred until a properly designed process can preserve employee history, project memberships, tasks and timesheets.

BR-19

Only ADMIN can modify project start and end dates. A date change is rejected if it would leave any existing task deadline outside the new start-to-end range.

BR-20

A MANAGER cannot be deactivated or changed to ADMIN while assigned to any ACTIVE project. ADMIN must first reassign all of that manager's ACTIVE projects. COMPLETED projects do not block deactivation or demotion.

BR-21

A project can be ACTIVE only if its assigned manager is an active MANAGER. Reopening a COMPLETED project requires an active MANAGER as its assigned manager. A COMPLETED project may keep its previous manager assignment after that manager is demoted or deactivated. Before such a project is reopened, ADMIN must reassign it to an active MANAGER.

BR-22

The system must always have at least one active ADMIN, even when multiple account changes are attempted concurrently.

BR-23

Only ADMIN can reassign a project's manager. The target must be a different, active MANAGER. Reassignment is allowed for both ACTIVE and COMPLETED projects. Project membership and task assignments remain unchanged. Task reviews still pending are handled by the new manager. Timesheet approvals still pending for the reassigned project transfer to the new manager for that project only. No authority over any unrelated project is transferred. The previous manager loses current access to the project. Every reassignment is audited with the previous manager, new manager, acting ADMIN and timestamp.

BR-24

Project-level authorization is evaluated against current project data on each request. Every task retains the ID of its creator. Every task approval or return and every timesheet approval or rejection retains the original reviewer's ID and timestamp. Manager reassignment never changes these historical records.

BR-25

The target of a manager assignment or reassignment must be an active MANAGER account.

6. Non-functional requirements

Most come directly from the spec.

ID

Requirement

Spec ref

NFR-ARC-01

At least 3 independent Spring Boot services, each owning its own database.

3.A, 3.B

NFR-ARC-02

All client traffic goes through the Spring Cloud Gateway. Services register with Eureka and call each other through OpenFeign or RestClient with timeouts and fallbacks.

3.A

NFR-ARC-03

Configuration is served by a Spring Cloud Config Server from a separate GitHub repository, with at least dev and docker profiles. A changed value can be shown taking effect live.

3.G

NFR-DAT-01

JPA entities are never exposed by controllers. Request and response DTOs are used.

3.B

NFR-DAT-02

Correct @Transactional boundaries. Lists support pagination and filtering.

3.B

NFR-SEC-01

Stateless JWT with Spring Security and BCrypt.

3.C

NFR-SEC-02

At least two roles, enforced on the server. This system has three.

3.C

NFR-SEC-03

Every permission in this document is enforced by the backend, regardless of what the UI shows.

3.C

NFR-SEC-04

CORS is configured once, at the Gateway, for the frontend origin only.

3.C

NFR-SEC-05

JWT keys, DB passwords and API keys never appear in code, the config repository, a Docker image or the frontend bundle.

3.C

NFR-SEC-06

After a user's role is changed, existing sessions and tokens must not keep the previous role's permissions. The exact mechanism (for example token lifetime, revocation or re-validation) is left to the JWT technical decision (section 8, item 3).

(project requirement)

NFR-SEC-07

Deactivating an account or changing its role invalidates all previously issued tokens for that user. Every component responsible for authorization enforces the latest acceptable token version for the user. Revocation takes effect within 30 seconds under normal service operation. The implementation and the JWT validation architecture stay open (section 8, item 3).

(project requirement)

NFR-SEC-08

If revocation information becomes too stale to guarantee the 30-second limit, protected requests fail closed (are rejected) until synchronization recovers.

(project requirement)

NFR-SEC-09

Each component responsible for authorization must complete initial synchronization of revocation information before it accepts authenticated traffic.

(project requirement)

NFR-API-01

@Valid on all incoming DTOs, and a central @RestControllerAdvice returning structured errors (ProblemDetail).

3.E

NFR-API-02

Springdoc OpenAPI in every service with a JWT security scheme, aggregated into one Swagger UI at the Gateway, plus an exported Postman collection that includes the AI endpoints.

3.E

NFR-OBS-01

Every service exports OpenTelemetry traces to Jaeger. One user action is one trace (Gateway, service, downstream call, DB), and logs include the traceId.

3.E

NFR-OBS-02

Spring Boot Actuator health and metrics endpoints are enabled.

3.E

NFR-TST-01

JUnit 5 and Mockito unit tests, plus 2 to 3 integration tests, all run in CI.

3.E

NFR-TST-02

Time-dependent rules (such as the future-date check on timesheets and the overdue status of tasks) use an injectable clock, so tests are deterministic.

(project requirement)

NFR-RES-01

The core application (tasks, projects, timesheets, user management) works when the AI model is unavailable.

4, 3.D

NFR-DEL-01

A multi-stage Dockerfile per service and for the frontend (slim JRE, non-root user), and one docker-compose.yml that starts everything with healthchecks and named volumes.

3.G

NFR-DEL-02

Only the Gateway and the frontend publish ports in Compose.

3.A

NFR-DEL-03

Secrets come from environment variables through a git-ignored .env, with a committed .env.example.

3.G

NFR-DEL-04

GitHub Actions CI: build, test, package. It runs only on pushes to main and on pull requests, caches Maven dependencies, builds images only on main, and is green on the final commit.

3.G

NFR-DOC-01

README (architecture diagram, quick start, environment variables, test users, CI badge), DEPLOYMENT.md, and a screenshot of one end-to-end Jaeger trace.

6

NFR-PRC-01

Incremental Git history with steady commits across the project.

5

NFR-PRF-01

Ordinary paginated list API requests return within 2 seconds under normal local demo conditions with up to 1,000 sample records, at a typical page size of 20 records. AI model response time is excluded.

(project target)

How NFR-PRF-01 will be checked: seed about 1,000 records, call the list endpoints with a page size of 20 and typical filters, and record the response times. The result is reported honestly in the testing phase.

7. Out of scope

Not built in this project:

Payroll and salary calculations

Online recruitment

Video conferencing

Chat or messaging between employees

Facial recognition or biometric attendance

Mobile applications

Payment processing

Inventory management

Client subscription and billing

Client login or client portal

Email or SMS notifications

File attachments on tasks

PDF or Excel export of reports

Automatic computer or activity tracking of employees

Public user registration

Employee profiles for ADMIN or MANAGER accounts

Timesheet submission by ADMIN or MANAGER

Role conversion between EMPLOYEE and ADMIN or MANAGER (deferred until a process can preserve employee history, project memberships, tasks and timesheets)

Client portfolios or manager-client authorization

8. Decisions deliberately left open

The following are not decided by this document. Each will be presented with its trade-offs and approved separately before it is used:

PostgreSQL or MySQL

Flyway migrations or Hibernate auto-DDL

JWT validation at the Gateway, in the services, or both (must satisfy NFR-SEC-06 to NFR-SEC-09)

Spring Boot 3.5.x or 4.x

9. Open items

ID

Item

Status

OI-1

The official university submission deadline is unconfirmed. Ask the instructor. 2027-01-05 is the author's own target.

OPEN

OI-2

Do ADMIN or MANAGER users have employee profiles?

Resolved 2026-12-21: No. Only EMPLOYEE accounts have employee profiles (FR-EM-06, BR-16).

OI-3

Who may create projects?

Resolved 2026-12-21 and confirmed after review of alternatives: Only ADMIN, who selects the client and assigns the manager (FR-PR-01). Client portfolios and manager-client authorization are not introduced in this version.

OI-4

Can MANAGER submit timesheets?

Resolved 2026-12-21: No. Only EMPLOYEE submits (FR-TS-08). MANAGER reviews timesheets of managed projects, and ADMIN any.

OI-5

May EMPLOYEE see the client's name on a project they belong to?

Resolved 2026-12-21: Yes, read-only, and nothing else about clients (FR-CL-05).

OI-6

Can ADMIN approve or return tasks?

Resolved 2026-12-21: No. Only the project's MANAGER (FR-TK-04, BR-15).

OI-7

Who may view audit records, and how (API, UI screen, or database only)? No audit screen is required in this version.

OPEN (Phase 2)

OI-8

Must an already-issued token stop working after deactivation?

Resolved 2026-12-21: Yes. Deactivation and role changes invalidate previously issued tokens within 30 seconds (FR-AU-06, NFR-SEC-07 to NFR-SEC-09). The mechanism stays open (section 8, item 3).

OI-9

Project managers: reassignment, and deactivation or demotion of a manager who has projects.

Resolved 2026-12-21: BR-20 to BR-25, FR-PR-09, and the recoverable workflow FR-AU-09 to FR-AU-11.

OI-10

Deactivating an EMPLOYEE who has open tasks, project memberships or unreviewed timesheets. BR-17 covers only login. No rule is defined yet, and none is assumed.

OPEN (Phase 2)

OI-11

Revocation-sync parameters and scope: the sync interval, the staleness limit after which protected requests fail closed (consistent with the 30-second guarantee), and which endpoints count as protected (login and health checks are expected to stay available).

OPEN (with the JWT decision)

OI-12

Manager change workflow details: how long the temporary restriction may last before automatic recovery, what ADMIN sees while a change is pending, and the outcome when a service is unreachable (expected: cancel, leaving the account unchanged).

OPEN (Phase 2)

10. Traceability note

Every requirement in section 6 cites the spec section it comes from. A full mapping from every spec line to a development phase is produced in Phase 0, Task 7 (docs/spec-traceability.md).

11. Revision history

Version

Date

Change

v0.1

2026-12-21

First draft

v0.2

2026-12-21

Resolved OI-2 to OI-6. Added FR-EM-06, FR-CL-05, BR-16, BR-17. Clarified FR-EM-04, FR-PR-01, FR-PR-04, FR-PR-05, FR-TK-01, FR-TK-04, FR-TS-08, FR-AI-05, FR-FE-02, BR-03, BR-06, BR-09, BR-15. Set the performance page size to 20 (NFR-PRF-01). Removed all PENDING markers.

v0.3

2026-12-21

Confirmed ADMIN-only project creation (OI-3). Role changes only between ADMIN and MANAGER (FR-AU-05, BR-18, NFR-SEC-06). ADMIN-only project date edits with rejection of conflicting changes (FR-PR-08, BR-19). BR-05 now date-only and inclusive. Timesheet "today" uses Africa/Addis_Ababa and an injectable clock (BR-13, NFR-TST-02). Added audit requirements (section 4.10, FR-AUD-01 to FR-AUD-04). Added open items OI-7 to OI-9.

v0.4

2026-12-21

Added the recoverable manager change workflow (FR-AU-09 to FR-AU-11). Deactivation now also invalidates issued tokens (FR-AU-06, NFR-SEC-07 to NFR-SEC-09; 30-second limit, fail closed, initial sync). Added manager reassignment (FR-PR-09, BR-23, BR-24) and manager rules (BR-20 to BR-22, BR-25). Updated FR-PR-01 and FR-PR-05. Expanded audit (FR-AUD-01 and FR-AUD-04, new FR-AUD-05 to FR-AUD-11). Added FR-AI-09 for stored AI conversations. Resolved OI-8 and OI-9. Added OI-10 to OI-12.

v0.5

2026-12-21

Clarifications only. FR-AU-09: pending-workflow behavior, cancellation and completion outcomes. BR-22: concurrent account changes. BR-21: COMPLETED projects may keep a demoted or deactivated manager until reassigned before reopening. FR-AUD-02: traceId, optional non-sensitive details, no secrets or sensitive request bodies. BR-23: pending timesheet approvals transfer for the reassigned project only. OI-12: removed the sub-question settled by FR-AU-09.

v0.6

2026-12-21

Targeted correction. FR-AU-09(a): the pending-workflow restriction now blocks only assigning a project to the manager or otherwise giving the manager responsibility for a project, and ADMIN can still reassign existing projects away. FR-AU-09: the v0.5 sentence on the restriction uses the same wording, for consistency. BR-01: an ACTIVE project must have an active MANAGER, and a COMPLETED project may retain an inactive manager (BR-21).

EthioWork AI — Requirements v0.6

10. Proposed changes in v0.7 (NOT APPROVED, 2026-12-23)

BR-26

A project's MANAGER or an ADMIN can mark an ACTIVE project COMPLETED only when every task in it is COMPLETED. A project with no tasks can be completed.

BR-27

A project member with TODO, IN_PROGRESS or IN_REVIEW tasks cannot be removed from the project. IN_REVIEW tasks are approved or returned first. COMPLETED tasks do not block removal and keep their assignee.

BR-28

The project's MANAGER can reassign a TODO or IN_PROGRESS task to another active EMPLOYEE who is a project member. The task becomes TODO. The old assignee, new assignee, old status, actor and time are kept.

BR-29

Deactivating an EMPLOYEE with unfinished tasks is allowed. Access ends, tasks, history and project memberships remain, and the MANAGER reassigns the tasks. Removal from a project follows BR-27.

If approved: BR-28 adds task reassignment (new scope). BR-29 answers only the task part of OI-10; pending timesheets stay open.

FR-PR-10

The project's MANAGER or an ADMIN marks an ACTIVE project COMPLETED, subject to BR-26.

FR-AUD-01 (addition)

Task reassignment is added to the actions that must be audited.
