package com.voiceshield.service;

import com.voiceshield.entity.CallSession;
import com.voiceshield.entity.RiskAssessment;
import com.voiceshield.repository.RiskAssessmentRepository;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ContextEngine {

    private final RiskAssessmentRepository riskAssessmentRepo;

    public ContextEngine(RiskAssessmentRepository riskAssessmentRepo) {
        this.riskAssessmentRepo = riskAssessmentRepo;
    }

    public static class ContextResult {
        public double riskScore;
        public List<String> reasons;

        public ContextResult(double riskScore, List<String> reasons) {
            this.riskScore = riskScore;
            this.reasons = reasons;
        }
    }

    /**
     * Compute context risk score from:
     * 1. Rapid risk escalation (EWMA jumping >20 in one chunk)
     * 2. Multiple high-risk chunks in sequence (3+ consecutive high scores)
     * 3. Session duration anomaly (very long sessions > 5min)
     */
    public ContextResult compute(UUID callId, CallSession session, int currentRiskScore) {
        List<String> reasons = new ArrayList<>();
        double contextScore = 0.0;

        // 1. Rapid escalation: if previous smoothed was low and now it's high
        var prevAssessment = riskAssessmentRepo.findLatestByCallId(callId);
        if (prevAssessment.isPresent()) {
            RiskAssessment prev = prevAssessment.get();
            int prevSmoothed = prev.getRiskScoreSmoothed() != null ? prev.getRiskScoreSmoothed() : 0;
            int jump = currentRiskScore - prevSmoothed;
            if (jump > 20) {
                contextScore += 0.3;
                reasons.add("rapid_escalation:" + jump);
            }
        }

        // 2. Multiple consecutive high-risk chunks
        var recentAssessments = riskAssessmentRepo.findRecentByCallId(callId, 5);
        long highCount = recentAssessments.stream()
                .filter(a -> a.getRiskScore() != null && a.getRiskScore() >= 40)
                .count();
        if (highCount >= 3) {
            contextScore += 0.3;
            reasons.add("consecutive_high_risk:" + highCount);
        }

        // 3. Session duration anomaly (>5 min = 300s)
        if (session.getStartedAt() != null) {
            long elapsedSeconds = java.time.Duration.between(
                    session.getStartedAt(), OffsetDateTime.now()).getSeconds();
            if (elapsedSeconds > 300) {
                contextScore += 0.2;
                reasons.add("long_session:" + elapsedSeconds + "s");
            } else if (elapsedSeconds > 600) {
                contextScore += 0.4;
                reasons.add("extended_session:" + elapsedSeconds + "s");
            }
        }

        // 4. Scenario flag boost
        String scenario = session.getScenarioFlag();
        if (scenario != null && !"STANDARD".equals(scenario)) {
            contextScore += 0.1;
            reasons.add("scenario_flag:" + scenario);
        }

        contextScore = Math.min(1.0, contextScore);
        return new ContextResult(contextScore, reasons);
    }
}
