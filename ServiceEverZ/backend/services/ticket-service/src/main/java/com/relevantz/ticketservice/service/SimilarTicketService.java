package com.relevantz.ticketservice.service;

import com.relevantz.ticketservice.dto.SimilarTicketResponse;
import com.relevantz.ticketservice.model.Ticket;
import com.relevantz.ticketservice.model.TicketStatus;
import com.relevantz.ticketservice.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Finds open tickets that are similar to a candidate being created.
 *
 * BUG FIXES (Sprint review):
 *   1. Candidates are now restricted to the SAME requester (userId) —
 *      previously every user's open tickets were searched, so one user
 *      would see "duplicate" warnings for tickets raised by someone else.
 *   2. Category AND Sub-Category must match before a ticket is even
 *      considered a candidate — previously a strong keyword/title overlap
 *      alone could push the score over the threshold even when the
 *      category/sub-category were completely different, surfacing
 *      unrelated tickets as "duplicates".
 *   3. The caller must supply userId + categoryId + subCategoryId; until
 *      those are known (i.e. before the user has actually chosen a
 *      category/sub-category) we return no results at all instead of
 *      guessing from the title alone.
 *
 * Similarity is determined by:
 *   1. Guaranteed category + sub-category match (baseline 20 pts)
 *   2. Metadata match  – same typeId / itemId (20 pts max)
 *   3. Keyword match   – words from the title overlap with existing subjects (60 pts max)
 *
 * Tickets scoring >= THRESHOLD are returned, capped at MAX_RESULTS.
 * Only OPEN / IN_PROGRESS / REOPENED tickets are considered.
 * This service is read-only and never modifies any ticket.
 */
@Service
@Transactional(readOnly = true)
public class SimilarTicketService {

    private static final int THRESHOLD   = 30;  // minimum score to appear in results
    private static final int MAX_RESULTS = 5;

    // Stop-words filtered out before keyword matching
    private static final Set<String> STOP_WORDS = Set.of(
            "i", "me", "my", "a", "an", "the", "is", "it", "to", "in", "on",
            "for", "of", "and", "or", "not", "with", "this", "that", "can",
            "cannot", "need", "please", "help", "issue", "problem", "unable",
            "getting", "have", "has", "had", "was", "are", "do", "does", "did"
    );

    private final TicketRepository ticketRepository;

    public SimilarTicketService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    /**
     * Returns similar open tickets for the given candidate parameters.
     *
     * @param title         Subject / title the user is currently typing
     * @param userId        The requester raising the new ticket — results are
     *                      restricted to THIS user's own tickets (FIX #1)
     * @param categoryId    Category selected in the form — required (FIX #3)
     * @param subCategoryId Sub-category selected in the form — required (FIX #3)
     * @param typeId        Type selected in the form (nullable)
     * @param itemId        Item selected in the form (nullable)
     */
    public List<SimilarTicketResponse> findSimilar(
            String title,
            Long userId,
            Long categoryId,
            Long subCategoryId,
            Long typeId,
            Long itemId) {

        // BUG FIX (duplicates not shown while creating a ticket): a matching
        // category + sub-category (+ item) is enough to surface similar tickets.
        // The title is optional — it only refines the score. It used to be
        // mandatory (and non-empty keywords required), so nothing was shown
        // until the requester had typed/filled everything in.

        // FIX #3: Category and sub-category are mandatory. Without them we
        // cannot reliably tell whether two tickets are actually about the
        // same issue, so we don't show any warning yet — the panel will
        // populate once the requester has filled in these details.
        if (userId == null || categoryId == null || subCategoryId == null) {
            return Collections.emptyList();
        }

        // BUG FIX: consider every non-cancelled ticket (open, assigned, on hold,
        // resolved AND closed) — closed tickets can be merged as duplicates too,
        // so they must be visible here as well.
        Set<TicketStatus> excludedStatuses = EnumSet.of(TicketStatus.CANCELLED, TicketStatus.REJECTED, TicketStatus.DRAFT);

        // FIX #1: restrict candidates to the SAME requester's tickets only.
        // FIX #2: restrict candidates to the SAME category + sub-category —
        // a keyword-only match against a different category is not a duplicate.
        List<Ticket> candidates = ticketRepository.findByUserIdOrderByUpdatedAtDesc(userId)
                .stream()
                .filter(t -> t.getStatus() == null || !excludedStatuses.contains(t.getStatus()))
                .filter(t -> categoryId.equals(t.getCategoryId()))
                .filter(t -> subCategoryId.equals(t.getSubCategoryId()))
                // when the requester has picked an item it must match as well
                .filter(t -> itemId == null || itemId.equals(t.getItemId()))
                .collect(Collectors.toList());

        Set<String> titleKeywords = extractKeywords(title);

        List<SimilarTicketResponse> results = new ArrayList<>();

        for (Ticket t : candidates) {
            int score = computeScore(t, titleKeywords, typeId, itemId);
            if (score >= THRESHOLD) {
                results.add(toResponse(t, score));
            }
        }

        // Sort by score descending, return top N
        return results.stream()
                .sorted(Comparator.comparingInt(SimilarTicketResponse::getMatchScore).reversed())
                .limit(MAX_RESULTS)
                .collect(Collectors.toList());
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Computes a similarity score 0–100 between a candidate and an existing ticket.
     * Category + sub-category are already guaranteed equal by the caller's
     * filtering, so they contribute a fixed baseline; type/item add up to
     * 20 pts and keyword overlap adds up to 60 pts.
     */
    private int computeScore(Ticket existing, Set<String> titleKeywords,
                              Long typeId, Long itemId) {
        // Baseline for the guaranteed category + sub-category match. The caller
        // has also already filtered on item when one was chosen, so a hit is
        // always at or above THRESHOLD even with no title text.
        int metaScore = 30;

        // Type (10 pts)
        if (typeId != null && typeId.equals(existing.getTypeId())) {
            metaScore += 10;
        }
        // Item (20 pts)
        if (itemId != null && itemId.equals(existing.getItemId())) {
            metaScore += 20;
        }

        // Keyword overlap on subject
        Set<String> existingKeywords = extractKeywords(existing.getSubject());
        int keywordScore = 0;
        if (!existingKeywords.isEmpty() && !titleKeywords.isEmpty()) {
            long matchCount = titleKeywords.stream().filter(existingKeywords::contains).count();
            keywordScore = (int) Math.round((double) matchCount / titleKeywords.size() * 50);
        }

        return Math.min(100, metaScore + keywordScore);
    }

    /**
     * Splits text into lowercase words, removes stop-words and short tokens.
     */
    private Set<String> extractKeywords(String text) {
        if (text == null || text.isBlank()) return Collections.emptySet();

        // Strip HTML tags (description may contain them)
        String plain = text.replaceAll("<[^>]+>", " ").toLowerCase();

        return Arrays.stream(plain.split("[^a-z0-9]+"))
                .filter(w -> w.length() >= 3)
                .filter(w -> !STOP_WORDS.contains(w))
                .collect(Collectors.toSet());
    }

    private SimilarTicketResponse toResponse(Ticket t, int score) {
        return new SimilarTicketResponse(
                t.getTicketId(),
                t.getTicketNumber(),
                t.getSubject(),
                t.getStatus() != null ? t.getStatus().name() : "OPEN",
                t.getCategoryName(),
                t.getSubCategoryName(),
                t.getItemName(),
                score
        );
    }
}
