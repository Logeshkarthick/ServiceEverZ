package com.relevantz.ticketservice.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.relevantz.ticketservice.model.CommentReaction;

@Repository
public interface CommentReactionRepository extends JpaRepository<CommentReaction, Long> {

    /** All reactions for a single comment */
    List<CommentReaction> findByCommentId(Long commentId);

    /** Reactions by a specific user on a specific comment */
    List<CommentReaction> findByCommentIdAndUserId(Long commentId, Long userId);

    /** All reactions for a list of comment IDs (bulk load) */
    List<CommentReaction> findByCommentIdIn(List<Long> commentIds);

    /** Find an exact reaction to support idempotent toggle */
    Optional<CommentReaction> findByCommentIdAndUserIdAndEmoji(Long commentId, Long userId, String emoji);

    /** Per-emoji counts for a single comment */
    @Query("""
        SELECT r.emoji AS emoji, COUNT(r) AS cnt
        FROM CommentReaction r
        WHERE r.commentId = :commentId
        GROUP BY r.emoji
    """)
    List<EmojiCount> countByEmoji(@Param("commentId") Long commentId);

    interface EmojiCount {
        String getEmoji();
        Long getCnt();
    }
}
