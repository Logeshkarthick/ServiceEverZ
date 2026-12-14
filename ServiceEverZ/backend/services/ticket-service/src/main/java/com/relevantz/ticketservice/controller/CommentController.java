package com.relevantz.ticketservice.controller;

import com.relevantz.ticketservice.dto.AddCommentRequest;
import com.relevantz.ticketservice.dto.CommentReactionRequest;
import com.relevantz.ticketservice.dto.CommentResponse;
import com.relevantz.ticketservice.dto.EditCommentRequest;
import com.relevantz.ticketservice.service.CommentService;
import com.relevantz.ticketservice.service.TicketService;
import jakarta.validation.Valid;
import org.apache.hc.core5.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/comments")
public class CommentController {

    private final TicketService  ticketService;
    private final CommentService commentService;

    public CommentController(TicketService ticketService, CommentService commentService) {
        this.ticketService  = ticketService;
        this.commentService = commentService;
    }

    // ── GET /api/comments/ticket/{ticketId} ───────────────────────────────────
    // Optional ?requesterId=<userId> enriches reactionCounts + myReactions
    @GetMapping("/ticket/{ticketId}")
    public ResponseEntity<List<CommentResponse>> getComments(
            @PathVariable Long ticketId,
            @RequestParam(required = false) Long requesterId) {

        return ResponseEntity.ok(commentService.getComments(ticketId, requesterId));
    }

    // ── POST /api/comments/ticket/{ticketId} ──────────────────────────────────
    @PostMapping("/ticket/{ticketId}")
    public ResponseEntity<CommentResponse> addComment(
            @PathVariable Long ticketId,
            @Valid @RequestBody AddCommentRequest req) {

        return ResponseEntity.status(HttpStatus.SC_CREATED)
                .body(commentService.addComment(ticketId, req));
    }

    // ── PATCH /api/comments/{commentId} ──────────────────────────────────────
    // US: Ticket Comment Editing — support personnel only, within 15 min
    @PatchMapping("/{commentId}")
    public ResponseEntity<CommentResponse> editComment(
            @PathVariable Long commentId,
            @Valid @RequestBody EditCommentRequest req) {

        return ResponseEntity.ok(commentService.editComment(commentId, req));
    }

    // ── POST /api/comments/{commentId}/reactions ──────────────────────────────
    // US: Comment Reactions — toggles a reaction (add if absent, remove if present)
    @PostMapping("/{commentId}/reactions")
    public ResponseEntity<CommentResponse> toggleReaction(
            @PathVariable Long commentId,
            @Valid @RequestBody CommentReactionRequest req) {

        return ResponseEntity.ok(commentService.toggleReaction(commentId, req));
    }
}
