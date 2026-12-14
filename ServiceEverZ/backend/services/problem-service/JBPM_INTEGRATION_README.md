# Problem Service — jBPM Integration

Implements use case **#31 (Problem-to-Known-Error Resolution)** using an embedded jBPM
7.74.1.Final engine — the same "lightweight, in-memory, no jbpm-persistence-jpa" pattern used
in `change-management-service` (see that service's `JBPM_INTEGRATION_README.md` for the full
rationale on avoiding the javax/Jakarta-Hibernate6 clash).

## What changed

| File | Purpose |
|---|---|
| `pom.xml` | Added `org.jbpm:jbpm-bpmn2`, `org.kie:kie-internal` (`7.74.1.Final`) + JAXB. |
| `resources/processes/problem-resolution-process.bpmn2` | Problem Logged → RCA → Workaround Published → Known Error Recorded → Permanent Fix → Closure, as a long-running process with a human-task wait state at each ITIL stage. |
| `resources/processes/problem-incident-link-process.bpmn2` | The "sub-process links to related Incidents" part of the use case — a short-lived, fully automatic sub-process spawned once per `ProblemIncidentLink`. |
| `workflow/WorkflowEngineService.java`, `PausingWorkItemHandler.java`, `PendingSignal.java` | Same engine pattern as change-management-service, adapted for this service's two processes. |
| `entity/Problem.java` | Added `processInstanceId` (debug/observability only). |
| `service/ProblemServiceImpl.java` | `createProblem` starts `problemResolutionProcess`; `submitRca`/`provideWorkaround`/`applyPermanentFix`/`closeProblem` each signal the matching wait node before applying their existing status/entity changes; `linkIncident`/`linkIncidents` (and the triggering-incident auto-link in `createProblem`) each spawn a `problemIncidentLinkProcess` sub-process instance; `reopenProblem` starts a brand-new process instance (the previous one already completed at Closure) parked again at "SubmitRca". |
| `exception/GlobalExceptionHandler.java` | Already had an `IllegalStateException` → `409 Conflict` handler — reused as-is (thrown by `WorkflowEngineService#signal` when a stage is called out of the expected order). |

No controller or DTO changes were needed — every existing endpoint signature
(`POST /problems`, `POST /{id}/rca`, `POST /{id}/workaround`, `POST /{id}/permanent-fix`,
`POST /{id}/close`, `POST /{id}/reopen`, `POST /{id}/link-incident(s)`) is unchanged; they now
just also drive the jBPM process underneath.

## Process design

```
problemResolutionProcess (long-running, one instance per Problem):
  Start ──▶ [SubmitRca] ──▶ [ProvideWorkaround] ──▶ [ApplyPermanentFix] ──▶ [CloseProblem] ──▶ End

problemIncidentLinkProcess (short-lived sub-process, one instance per link event):
  Start ──▶ (script: record link) ──▶ End
```

`[SubmitRca]`, `[ProvideWorkaround]`, `[ApplyPermanentFix]`, `[CloseProblem]` are custom BPMN2
tasks (`drools:taskName`) backed by `PausingWorkItemHandler` — the process genuinely parks at
each one, exactly modelling "human tasks at each ITIL stage," until the matching REST call
signals it forward. No exclusive gateways were needed here (unlike the CAB process in
change-management-service) since this lifecycle has no branching — it's the same
straight-line sequence `ProblemStatus` already encodes.

## Behavioural note (intentional tightening)

Previously, `submitRca` / `provideWorkaround` / `applyPermanentFix` could be called in any
order as long as the problem wasn't `RESOLVED`/`CLOSED` (e.g. you could call
`applyPermanentFix` before ever calling `submitRca`). Now that each call also signals its
BPMN wait node, calling a stage out of order throws `IllegalStateException` → `409 Conflict`
("Process ... is not currently waiting at task '...'"). This matches what the use case asks
for — enforcing the ITIL stage order as a real process — but it is a behaviour change worth
knowing about if any existing client code relied on being able to skip/reorder stages.

## Verification caveat

Same as the change-management-service delivery: built and checked by hand in a sandbox
without Maven/internet access (XML well-formedness, node/flow cross-references,
`drools:taskName` ↔ registered-handler matching, brace/paren balance) — `mvn clean install`
itself could not be run here. Please build locally and send back any compiler error and I'll
fix it directly.
