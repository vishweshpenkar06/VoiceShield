package com.voiceshield.repository;

import com.voiceshield.entity.RiskAssessment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RiskAssessmentRepository extends JpaRepository<RiskAssessment, UUID> {

    @Query("SELECT r FROM RiskAssessment r WHERE r.callId = ?1 ORDER BY r.ts DESC LIMIT 1")
    Optional<RiskAssessment> findLatestByCallId(UUID callId);

    @Query("SELECT r FROM RiskAssessment r WHERE r.callId = ?1 ORDER BY r.ts DESC LIMIT ?2")
    List<RiskAssessment> findRecentByCallId(UUID callId, int limit);

    @Modifying
    @Transactional
    @Query("DELETE FROM RiskAssessment r WHERE r.ts < ?1")
    int deleteByTsBefore(OffsetDateTime cutoff);
}
