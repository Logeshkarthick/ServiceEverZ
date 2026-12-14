package com.relevantz.ticketservice.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.relevantz.ticketservice.model.TicketComment;

public class CommentResponse {

    private Long id;
    private Long ticketId;
    private Long userId;
    private String comment;
    private LocalDateTime createdAt;
    private String authorName;
    private String authRole;
    private String channel;

    // ── Edit fields (US: Ticket Comment Editing) ──────────────────────────────
    private boolean edited;
    private LocalDateTime editedAt;

    // ── Reaction fields (US: Comment Reactions) ───────────────────────────────
    /** Map of emoji key → count, e.g. {"LIKE": 3, "THANKS": 1} */
    private Map<String, Long> reactionCounts;
    /** Emoji keys that the requesting user has already reacted with */
    private List<String> myReactions;

    // ── Factory ───────────────────────────────────────────────────────────────

    public static CommentResponse from(TicketComment c) {
        CommentResponse r = new CommentResponse();
        r.id        = c.getCommentID();
        r.ticketId  = c.getTicketId();
        r.userId    = c.getUserId();
        r.comment   = c.getComment();
        r.createdAt = c.getCreatedAt();
        r.authorName = c.getAuthorName();
        r.authRole  = c.getAuthorRole();
        r.channel   = c.getChannel();
        r.edited    = c.isEdited();
        r.editedAt  = c.getEditedAt();
        return r;
    }

    // ── Getters / Setters ─────────────────────────────────────────────────────

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getTicketId() { return ticketId; }
    public void setTicketId(Long ticketId) { this.ticketId = ticketId; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }

    public String getAuthRole() { return authRole; }
    public void setAuthRole(String authRole) { this.authRole = authRole; }

    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }

    public boolean isEdited() { return edited; }
    public void setEdited(boolean edited) { this.edited = edited; }

    public LocalDateTime getEditedAt() { return editedAt; }
    public void setEditedAt(LocalDateTime editedAt) { this.editedAt = editedAt; }

    public Map<String, Long> getReactionCounts() { return reactionCounts; }
    public void setReactionCounts(Map<String, Long> reactionCounts) { this.reactionCounts = reactionCounts; }

    public List<String> getMyReactions() { return myReactions; }
    public void setMyReactions(List<String> myReactions) { this.myReactions = myReactions; }
}
