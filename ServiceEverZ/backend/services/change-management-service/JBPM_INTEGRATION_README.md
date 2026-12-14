# Change Management Service — jBPM Integration

Implements use cases **#31 (CAB Process)** and **#38 (Freeze Window Request & Approval)**
using an embedded jBPM 7.74.1.Final engine.

## Why "embedded, no persistence" jBPM (and not the full jBPM/KIE Server)

jBPM's full stack (`jbpm-persistence-jpa`, `jbpm-human-task-service`, `kie-server-*`)
pulls in a **javax.persistence + Hibernate 5** stack that clashes with Spring Boot 3.2's
**Jakarta EE 9 + Hibernate 6** stack this service already uses for its own JPA entities.
Mixing the two reliably is the exact class of problem noted in earlier ServiceEverZ work on
Hibernate 6 / jBPM 7.x incompatibilities.

Instead, this integration uses only `jbpm-bpmn2` + `kie-internal` to parse BPMN2 XML and run
an **in-memory, per-process-instance `KieSession`** — no JPA involvement from jBPM at all, so
there's no version clash. This is the same "self-managed process" pattern used in most
jBPM-with-Spring-Boot tutorials/examples.

**Trade-off:** an in-flight process's *token position* lives only in this JVM's memory and is
lost on app restart. The actual business data (`ChangePlan` / `FreezeWindowApprovalRequest`
rows, their `status`, audit logs) is still fully persisted to MySQL on every transition, so a
restart never silently corrupts data — it would just require re-submitting the one in-flight
approval step. Production hardening would add `jbpm-persistence-jpa` (with a jakarta-aligned
Hibernate) or move to a Kogito-based engine.

## What changed

| File | Purpose |
|---|---|
| `pom.xml` | Added `org.jbpm:jbpm-bpmn2`, `org.kie:kie-internal` (both `7.74.1.Final`) + JAXB (needed by jBPM's BPMN2 parser on JDK 17). |
| `resources/processes/cab-process.bpmn2` | Use case #31 — Submit → Manager Review → Freeze-Window Check → Approve/Reject → Implement → Close, as BPMN2 with exclusive gateways. |
| `resources/processes/freeze-window-approval-process.bpmn2` | Use case #38 — Freeze window request → Manager Review → Approve/Reject. |
| `workflow/WorkflowEngineService.java` | Loads both BPMN2 files into one `KieBase`; starts/signals process instances. |
| `workflow/PausingWorkItemHandler.java` | Generic handler backing the "wait for a human" BPMN task nodes (ManagerReview, ManualOverride, Implement, Close, FreezeManagerReview). |
| `workflow/handlers/FreezeConflictCheckHandler.java` | The automatic "Freeze-Window Conflict Check" decision node — queries `FreezeWindowRepository` for an overlap and routes the gateway. |
| `enums/ChangeStatus.java` | Added `FREEZE_CONFLICT`, `IMPLEMENTED`, `CLOSED` (additive — nothing removed). |
| `entity/ChangePlan.java` | Added `processInstanceId` (debug/observability only). |
| `entity/FreezeWindowApprovalRequest.java`, `enums/FreezeApprovalStatus.java`, its repository/DTOs/service/controller | New use-case-#38 request/approval flow, separate from the existing direct-create `/freeze-windows` endpoint (left untouched). |
| `service/impl/ChangePlanServiceImpl.java` | `submitForApproval`/`makeDecision` now start/signal the CAB process instead of a manual if/else chain; added `resolveFreezeConflict`, `markImplemented`, `closeChange`. |
| `controller/ChangePlanController.java` | Added `POST /{id}/freeze-conflict-decision`, `POST /{id}/implement`, `POST /{id}/close`. |
| `exception/GlobalExceptionHandler.java` | Added an `IllegalStateException` → `409 Conflict` handler (thrown by `WorkflowEngineService` when a process isn't parked where a call expects). |

## New/changed API surface

### Change plans (`/api/change-management/change-plans`)
- `POST /{id}/submit?spId=` — unchanged signature; now also starts `cabProcess`.
- `POST /{id}/decision` — unchanged signature; may now return status `FREEZE_CONFLICT` (freeze-window overlap detected, awaiting manual override) instead of only `APPROVED`.
- `POST /{id}/freeze-conflict-decision` **(new)** — body `{ "managerId": 1, "proceed": true|false, "comment": "..." }`. Only valid while status is `FREEZE_CONFLICT`.
- `POST /{id}/implement?actorId=` **(new)** — only valid while status is `APPROVED`. Moves to `IMPLEMENTED`.
- `POST /{id}/close?actorId=&comment=` **(new)** — only valid while status is `IMPLEMENTED`. Moves to `CLOSED` (terminal).

### Freeze window approval requests (`/api/change-management/freeze-window-requests`) — new
- `POST /` — body `{ "reasonCode": "...", "reasonDetail": "...", "freezeStart": "...", "freezeEnd": "...", "requestedByManagerId": 1 }`.
- `POST /{id}/decision` — body `{ "decidedByManagerId": 2, "decision": "APPROVED"|"REJECTED", "comment": "..." }`. On `APPROVED`, creates the real `FreezeWindow` row and broadcasts the existing freeze-window email.
- `GET /`, `GET /pending`, `GET /{id}`.

The existing `/api/change-management/freeze-windows` endpoints (direct create, no approval)
are untouched, for cases where a single authorized manager still needs to declare an
immediate freeze without going through review.

## A note on verification

This was built and internally checked (balanced braces, cross-referenced BPMN node/flow ids,
`drools:taskName` values matched against registered handlers, XML well-formedness) inside a
sandboxed environment **without internet/Maven access**, so `mvn clean install` could not be
run here. Please build it in your normal environment first — if `mvn compile` reports any
error, paste it back and I'll fix it directly rather than guessing.
