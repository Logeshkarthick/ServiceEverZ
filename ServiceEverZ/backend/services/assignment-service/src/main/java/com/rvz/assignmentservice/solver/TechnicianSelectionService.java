package com.rvz.assignmentservice.solver;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import ai.timefold.solver.core.api.solver.Solver;
import ai.timefold.solver.core.api.solver.SolverFactory;

/**
 * Single entry point for TimeFold. Every caller — the single-ticket auto path
 * in triggerAssignment, the reassignment-timeout path, and the batch path for
 * a flood of tickets — builds a List<PlanningTicket> (size 1 or many) and a
 * List<Technician>, and calls selectBestTechnicians() the same way. There is
 * no single-ticket special case: a list of one ticket is just a batch of one.
 */
@Service
public class TechnicianSelectionService {

    private final SolverFactory<TechnicianAssignmentSolution> solverFactory;

    public TechnicianSelectionService(SolverFactory<TechnicianAssignmentSolution> solverFactory) {
        this.solverFactory = solverFactory;
    }

    /** @return ticketId -> chosen Technician, one entry per input ticket. */
    public Map<Long, Technician> selectBestTechnicians(List<PlanningTicket> tickets, List<Technician> technicians) {
        if (technicians == null || technicians.isEmpty()) {
            throw new IllegalStateException("No eligible technicians available for assignment");
        }
        if (tickets == null || tickets.isEmpty()) {
            return Map.of();
        }

        TechnicianAssignmentSolution problem = new TechnicianAssignmentSolution(technicians, tickets);
        Solver<TechnicianAssignmentSolution> solver = solverFactory.buildSolver();
        TechnicianAssignmentSolution solved = solver.solve(problem);

        return solved.getTickets().stream()
                .collect(Collectors.toMap(PlanningTicket::getTicketId, PlanningTicket::getAssignedTechnician));
    }
}
