package com.relevantz.ticketservice.service;

import com.relevantz.ticketservice.dto.AddCommentRequest;
import com.relevantz.ticketservice.dto.CommentReactionRequest;
import com.relevantz.ticketservice.dto.CommentResponse;
import com.relevantz.ticketservice.dto.EditCommentRequest;
import com.relevantz.ticketservice.exception.BadRequestException;
import com.relevantz.ticketservice.exception.ResourceNotFoundException;
import com.relevantz.ticketservice.model.CommentReaction;
import com.relevantz.ticketservice.model.TicketComment;
import com.relevantz.ticketservice.repository.CommentReactionRepository;
import com.relevantz.ticketservice.repository.TicketCommentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CommentService {

    private static final int EDIT_WINDOW_MINUTES = 15;

    private static final Set<String> SUPPORTED_EMOJIS = Set.of("LIKE", "ACKNOWLEDGED", "THANKS");

    private final TicketCommentRepository commentRepo;
    private final CommentReactionRepository reactionRepo;

    public CommentService(TicketCommentRepository commentRepo,
                          CommentReactionRepository reactionRepo) {
        this.commentRepo  = commentRepo;
        this.reactionRepo = reactionRepo;
    }

    // ── GET COMMENTS ──────────────────────────────────────────────────────────

    public List<CommentResponse> getComments(Long ticketId) {
        return getComments(ticketId, null);
    }

    /**
     * Returns comments for a ticket, enriched with reaction counts.
     * If requestingUserId is provided, also marks which emojis that user has reacted with.
     */
    public List<CommentResponse> getComments(Long ticketId, Long requestingUserId) {
        List<TicketComment> comments =
                commentRepo.findByTicketIdOrderByCreatedAtAsc(ticketId);

        List<Long> commentIds = comments.stream()
                .map(TicketComment::getCommentID)
                .toList();

        // Bulk-load all reactions for these comments
        List<CommentReaction> allReactions = reactionRepo.findByCommentIdIn(commentIds);

        // Group reactions by commentId
        Map<Long, List<CommentReaction>> byComment = allReactions.stream()
                .collect(Collectors.groupingBy(CommentReaction::getCommentId));

        return comments.stream().map(c -> {
            CommentResponse r = CommentResponse.from(c);

            List<CommentReaction> cReactions = byComment.getOrDefault(c.getCommentID(), List.of());

            // Reaction counts per emoji
            Map<String, Long> counts = cReactions.stream()
                    .collect(Collectors.groupingBy(CommentReaction::getEmoji, Collectors.counting()));
            r.setReactionCounts(counts);

            // Emojis this user has already used
            if (requestingUserId != null) {
                List<String> mine = cReactions.stream()
                        .filter(rx -> requestingUserId.equals(rx.getUserId()))
                        .map(CommentReaction::getEmoji)
                        .toList();
                r.setMyReactions(mine);
            }

            return r;
        }).toList();
    }

    // ── ADD COMMENT ───────────────────────────────────────────────────────────

    public CommentResponse addComment(Long ticketId, AddCommentRequest req) {
        TicketComment c = new TicketComment();
        c.setTicketId(ticketId);
        c.setUserId(req.getAuthorId());
        c.setComment(req.getBody());
        c.setCreatedBy(req.getAuthorId());
        c.setAuthorName(req.getAuthorName());
        c.setAuthorRole(req.getAuthorRole());
        c.setChannel(req.getChannel());
        return CommentResponse.from(commentRepo.save(c));
    }

    // ── EDIT COMMENT (US: Ticket Comment Editing) ─────────────────────────────

    @Transactional
    public CommentResponse editComment(Long commentId, EditCommentRequest req) {
        TicketComment c = commentRepo.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId));

        // Ownership check
        if (!c.getUserId().equals(req.getRequesterId())) {
            throw new BadRequestException("You can only edit your own comments");
        }

        // 15-minute edit window
        LocalDateTime deadline = c.getCreatedAt().plusMinutes(EDIT_WINDOW_MINUTES);
        if (LocalDateTime.now().isAfter(deadline)) {
            throw new BadRequestException("Edit window of " + EDIT_WINDOW_MINUTES + " minutes has expired");
        }

        // Preserve original in audit log on first edit
        if (!c.isEdited()) {
            c.setOriginalComment(c.getComment());
        }

        c.setComment(req.getBody());
        c.setEdited(true);
        c.setEditedAt(LocalDateTime.now());

        return CommentResponse.from(commentRepo.save(c));
    }

    // ── REACTIONS (US: Comment Reactions) ─────────────────────────────────────

    /**
     * Toggle: if the user has already reacted with this emoji, remove it; otherwise add it.
     * Returns the updated CommentResponse with fresh reaction counts.
     */
    @Transactional
    public CommentResponse toggleReaction(Long commentId, CommentReactionRequest req) {
        String emoji = req.getEmoji().toUpperCase();
        if (!SUPPORTED_EMOJIS.contains(emoji)) {
            throw new BadRequestException("Unsupported emoji: " + emoji + ". Allowed: " + SUPPORTED_EMOJIS);
        }

        TicketComment comment = commentRepo.findById(commentId)
                .orElseThrow(() -> new ResourceNotFoundException("Comment not found: " + commentId));

        Optional<CommentReaction> existing =
                reactionRepo.findByCommentIdAndUserIdAndEmoji(commentId, req.getUserId(), emoji);

        if (existing.isPresent()) {
            reactionRepo.delete(existing.get());
        } else {
            CommentReaction reaction = new CommentReaction();
            reaction.setCommentId(commentId);
            reaction.setUserId(req.getUserId());
            reaction.setEmoji(emoji);
            reactionRepo.save(reaction);
        }

        // Return refreshed response
        CommentResponse r = CommentResponse.from(comment);

        List<CommentReaction> allReactions = reactionRepo.findByCommentId(commentId);
        Map<String, Long> counts = allReactions.stream()
                .collect(Collectors.groupingBy(CommentReaction::getEmoji, Collectors.counting()));
        r.setReactionCounts(counts);

        List<String> myReactions = allReactions.stream()
                .filter(rx -> req.getUserId().equals(rx.getUserId()))
                .map(CommentReaction::getEmoji)
                .toList();
        r.setMyReactions(myReactions);

        return r;
    }
}
