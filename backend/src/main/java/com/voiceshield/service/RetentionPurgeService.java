package com.voiceshield.service;

import com.voiceshield.entity.Policy;
import com.voiceshield.repository.AuditEventRepository;
import com.voiceshield.repository.CallSessionRepository;
import com.voiceshield.repository.IncidentRepository;
import com.voiceshield.repository.PolicyRepository;
import com.voiceshield.repository.RiskAssessmentRepository;
import com.voiceshield.repository.TranscriptSegmentRepository;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class RetentionPurgeService {

    private static final Logger log = LoggerFactory.getLogger(RetentionPurgeService.class);

    private final PolicyRepository policyRepo;
    private final RiskAssessmentRepository riskAssessmentRepo;
    private final TranscriptSegmentRepository transcriptRepo;
    private final IncidentRepository incidentRepo;
    private final AuditEventRepository auditEventRepo;
    private final CallSessionRepository callSessionRepo;
    private final EntityManager entityManager;

    public RetentionPurgeService(PolicyRepository policyRepo,
                                  RiskAssessmentRepository riskAssessmentRepo,
                                  TranscriptSegmentRepository transcriptRepo,
                                  IncidentRepository incidentRepo,
                                  AuditEventRepository auditEventRepo,
                                  CallSessionRepository callSessionRepo,
                                  EntityManager entityManager) {
        this.policyRepo = policyRepo;
        this.riskAssessmentRepo = riskAssessmentRepo;
        this.transcriptRepo = transcriptRepo;
        this.incidentRepo = incidentRepo;
        this.auditEventRepo = auditEventRepo;
        this.callSessionRepo = callSessionRepo;
        this.entityManager = entityManager;
    }

    /**
     * Purge expired data based on retention policy.
     * Runs daily at 3 AM.
     */
    @Scheduled(cron = "0 0 3 * * ?")
    @Transactional
    public void purgeExpiredData() {
        var policyOpt = policyRepo.findActive();
        if (policyOpt.isEmpty()) {
            log.warn("No active policy found, skipping retention purge");
            return;
        }

        Policy policy = policyOpt.get();
        boolean retainEvidence = Boolean.TRUE.equals(policy.getRetainEvidenceAudio());
        int retentionDays = policy.getEvidenceRetentionDays() != null
                ? policy.getEvidenceRetentionDays() : 90;

        if (retainEvidence) {
            log.info("Retention: evidence retention ON, skipping purge (retention={}d)", retentionDays);
            return;
        }

        OffsetDateTime cutoff = OffsetDateTime.now().minusDays(retentionDays);
        log.info("Retention: purging data older than {} ({} days)", cutoff, retentionDays);

        try {
            // Find old call IDs
            var oldCalls = callSessionRepo.findAll().stream()
                    .filter(c -> c.getStartedAt() != null && c.getStartedAt().isBefore(cutoff))
                    .map(c -> c.getId())
                    .toList();

            if (oldCalls.isEmpty()) {
                log.info("Retention: no old calls to purge");
                return;
            }

            // Purge transcript segments for old calls
            for (UUID callId : oldCalls) {
                transcriptRepo.findByCallIdOrderByStartTs(callId)
                        .forEach(transcriptRepo::delete);
            }
            log.info("Purged transcripts for {} old calls", oldCalls.size());

            // Purge old risk assessments (by timestamp directly)
            int assessmentsPurged = riskAssessmentRepo.deleteByTsBefore(cutoff);
            log.info("Purged {} risk assessments", assessmentsPurged);

            log.info("Retention purge complete");
        } catch (Exception e) {
            log.error("Retention purge failed: {}", e.getMessage(), e);
        }
    }

    /**
     * Get current retention status.
     */
    public RetentionStatus getStatus() {
        var policyOpt = policyRepo.findActive();
        if (policyOpt.isEmpty()) {
            return new RetentionStatus(false, 90, "No active policy");
        }
        Policy policy = policyOpt.get();
        boolean retain = Boolean.TRUE.equals(policy.getRetainEvidenceAudio());
        int days = policy.getEvidenceRetentionDays() != null ? policy.getEvidenceRetentionDays() : 90;
        return new RetentionStatus(retain, days, retain ? "RETAINING" : "PURGING");
    }

    public record RetentionStatus(boolean retainEvidenceAudio, int retentionDays, String mode) {}
}

