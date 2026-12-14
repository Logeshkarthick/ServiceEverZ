package com.rvz.serviceeverz.repository;

import com.rvz.serviceeverz.entity.ProblemNote;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProblemNoteRepository extends JpaRepository<ProblemNote, Long> {

    /** All notes for a given problem, most recent first */
    List<ProblemNote> findByProblemIdOrderByCreatedAtDesc(Long problemId);

    /** A single note scoped to its parent problem, so edits cannot cross problems */
    Optional<ProblemNote> findByIdAndProblemId(Long noteId, Long problemId);

    void deleteByProblemId(Long problemId);
}
