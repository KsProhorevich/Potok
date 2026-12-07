package kursach.server.repository;

import kursach.server.domain.Recommendation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RecommendationRepository extends JpaRepository<Recommendation, UUID> {
    List<Recommendation> findByAnomaly_IdOrderByCreatedAtAsc(UUID anomalyId);

    void deleteByAnomaly_Id(UUID anomalyId);
}
