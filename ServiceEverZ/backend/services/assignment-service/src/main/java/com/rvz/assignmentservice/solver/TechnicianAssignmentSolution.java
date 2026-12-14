package com.rvz.assignmentservice.solver;

import java.util.List;

import ai.timefold.solver.core.api.domain.solution.PlanningEntityCollectionProperty;
import ai.timefold.solver.core.api.domain.solution.PlanningScore;
import ai.timefold.solver.core.api.domain.solution.PlanningSolution;
import ai.timefold.solver.core.api.domain.solution.ProblemFactCollectionProperty;
import ai.timefold.solver.core.api.domain.valuerange.ValueRangeProvider;
import ai.timefold.solver.core.api.score.buildin.hardsoft.HardSoftScore;

@PlanningSolution
public class TechnicianAssignmentSolution {

    @ProblemFactCollectionProperty
    @ValueRangeProvider(id = "technicianRange")
    private List<Technician> technicians;

    @PlanningEntityCollectionProperty
    private List<PlanningTicket> tickets;

    @PlanningScore
    private HardSoftScore score;

    public TechnicianAssignmentSolution() {}

    public TechnicianAssignmentSolution(List<Technician> technicians, List<PlanningTicket> tickets) {
        this.technicians = technicians;
        this.tickets = tickets;
    }

    public List<Technician> getTechnicians() { return technicians; }
    public void setTechnicians(List<Technician> technicians) { this.technicians = technicians; }

    public List<PlanningTicket> getTickets() { return tickets; }
    public void setTickets(List<PlanningTicket> tickets) { this.tickets = tickets; }

    public HardSoftScore getScore() { return score; }
    public void setScore(HardSoftScore score) { this.score = score; }
}
