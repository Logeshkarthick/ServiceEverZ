package com.rvz.serviceeverz.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.rvz.serviceeverz.entity.ProblemIncidentLink;

public interface ProblemIncidentLinkRepository extends JpaRepository<ProblemIncidentLink, Long> {
	List<ProblemIncidentLink> findAllByProblemId(Long problemId);

	boolean existsByProblemIdAndIncidentId(Long problemId, Long incidentId);

	List<ProblemIncidentLink> findAllByIncidentId(Long incidentId);

	/** Used by unlink: fetch a specific link scoped to its parent problem so a
	 *  caller can't unlink a row that belongs to a different problem. */
	Optional<ProblemIncidentLink> findByIdAndProblemId(Long id, Long problemId);

	/** Used by Trending Problems: how many distinct incidents are linked to a problem */
	long countByProblemId(Long problemId);
}
