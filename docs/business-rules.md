# EthioWork AI Business Rules

2026-12-23

## Approved rules (Requirements v0.6)

| ID | Rule |
| --- | --- |
| BR-01 | A project must have a valid client and an assigned manager. An ACTIVE project must have an active MANAGER as its assigned manager. A COMPLETED project may retain a manager who is no longer active (BR-21). |
| BR-02 | A task must belong to an existing project. |
| BR-03 | A completed project accepts no new tasks unless reopened by ADMIN or the project's MANAGER. |
| BR-04 | Project dates must be valid: the end date is not before the start date. |
| BR-05 | A task deadline must be a valid date-only value (no time) and fall within its project's start and end dates, inclusive. |
| BR-06 | A manager can assign tasks only to EMPLOYEE accounts who are members of the relevant project. |
| BR-07 | A manager can manage and review only the projects assigned to them. |
| BR-08 | An employee can update only tasks assigned to them. |
| BR-09 | Employees cannot directly mark tasks COMPLETED. Approval by the project's manager is required. |
| BR-10 | A task cannot become COMPLETED without passing through IN_REVIEW. |
| BR-11 | An employee can submit timesheets only for projects they belong to. |
| BR-12 | If a timesheet references a task, that task must belong to the selected project. |
| BR-13 | A manager can review only timesheets for projects they manage. No one can approve their own timesheet (in this version this holds structurally, because only EMPLOYEE accounts submit and only ADMIN or MANAGER approve; the rule stays as a safeguard). Timesheet hours must be greater than 0 and at most 24 per entry. The timesheet date is a date-only value and cannot be in the future, where "today" is determined in the business timezone Africa/Addis_Ababa. There is no additional backdating restriction. |
| BR-14 | AI tools enforce exactly the same authorization rules as the normal application APIs. The backend decides access, never the model. |
| BR-15 | ADMIN does not perform employee task work and cannot approve, return or modify task progress. ADMIN can view and approve or reject timesheets across the company. |
| BR-16 | Only EMPLOYEE accounts have employee profiles, can be project members, and can be task assignees. A MANAGER is linked to a project only as its manager. |
| BR-17 | Deactivating an employee also deactivates the linked Identity account, so that the user can no longer log in. |
| BR-18 | A user's role can be changed only between ADMIN and MANAGER. Changing between EMPLOYEE and ADMIN or MANAGER is not supported in version 1. It is deferred until a properly designed process can preserve employee history, project memberships, tasks and timesheets. |
| BR-19 | Only ADMIN can modify project start and end dates. A date change is rejected if it would leave any existing task deadline outside the new start-to-end range. |
| BR-20 | A MANAGER cannot be deactivated or changed to ADMIN while assigned to any ACTIVE project. ADMIN must first reassign all of that manager's ACTIVE projects. COMPLETED projects do not block deactivation or demotion. |
| BR-21 | A project can be ACTIVE only if its assigned manager is an active MANAGER. Reopening a COMPLETED project requires an active MANAGER as its assigned manager. A COMPLETED project may keep its previous manager assignment after that manager is demoted or deactivated. Before such a project is reopened, ADMIN must reassign it to an active MANAGER. |
| BR-22 | The system must always have at least one active ADMIN, even when multiple account changes are attempted concurrently. |
| BR-23 | Only ADMIN can reassign a project's manager. The target must be a different, active MANAGER. Reassignment is allowed for both ACTIVE and COMPLETED projects. Project membership and task assignments remain unchanged. Task reviews still pending are handled by the new manager. Timesheet approvals still pending for the reassigned project transfer to the new manager for that project only. No authority over any unrelated project is transferred. The previous manager loses current access to the project. Every reassignment is audited with the previous manager, new manager, acting ADMIN and timestamp. |
| BR-24 | Project-level authorization is evaluated against current project data on each request. Every task retains the ID of its creator. Every task approval or return and every timesheet approval or rejection retains the original reviewer's ID and timestamp. Manager reassignment never changes these historical records. |
| BR-25 | The target of a manager assignment or reassignment must be an active MANAGER account. |

## Proposed rules (not approved)

| ID | Rule |
| --- | --- |
| BR-26 | A project's MANAGER or an ADMIN can mark an ACTIVE project COMPLETED only when every task in it is COMPLETED. A project with no tasks can be completed. |
| BR-27 | A project member with TODO, IN_PROGRESS or IN_REVIEW tasks cannot be removed from the project. IN_REVIEW tasks are approved or returned first. COMPLETED tasks do not block removal and keep their assignee. |
| BR-28 | The project's MANAGER can reassign a TODO or IN_PROGRESS task to another active EMPLOYEE who is a project member. The task becomes TODO. The old assignee, new assignee, old status, actor and time are kept. |
| BR-29 | Deactivating an EMPLOYEE with unfinished tasks is allowed. Access ends, tasks, history and project memberships remain, and the MANAGER reassigns the tasks. Removal from a project follows BR-27. |
