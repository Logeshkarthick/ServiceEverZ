package com.serviceeverz.rmoservice.report.dto;
 
public class ProjectStatusSummary {
 
    private long totalProjects;
    private long active;
    private long onHold;
    private long completed;
    private long closed;
    private long totalMembers;
 
    public ProjectStatusSummary() {}
 
    public ProjectStatusSummary(long totalProjects, long active, long onHold,
                                 long completed, long closed, long totalMembers) {
        this.totalProjects = totalProjects;
        this.active = active;
        this.onHold = onHold;
        this.completed = completed;
        this.closed = closed;
        this.totalMembers = totalMembers;
    }
 
    public long getTotalProjects() { return totalProjects; }
    public void setTotalProjects(long totalProjects) { this.totalProjects = totalProjects; }
 
    public long getActive() { return active; }
    public void setActive(long active) { this.active = active; }
 
    public long getOnHold() { return onHold; }
    public void setOnHold(long onHold) { this.onHold = onHold; }
 
    public long getCompleted() { return completed; }
    public void setCompleted(long completed) { this.completed = completed; }
 
    public long getClosed() { return closed; }
    public void setClosed(long closed) { this.closed = closed; }
 
    public long getTotalMembers() { return totalMembers; }
    public void setTotalMembers(long totalMembers) { this.totalMembers = totalMembers; }
}
 