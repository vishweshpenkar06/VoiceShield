package com.voiceshield.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "call_sessions")
public class CallSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "claimed_identity_id")
    private UUID claimedIdentityId;

    @Column(name = "operator_id")
    private UUID operatorId;

    @Column(nullable = false)
    private String status;

    @Column(name = "scenario_flag")
    private String scenarioFlag = "STANDARD";

    @Column(name = "final_risk_score")
    private Integer finalRiskScore;

    @Column(name = "final_action")
    private String finalAction;

    @Column(name = "started_at")
    private OffsetDateTime startedAt = OffsetDateTime.now();

    @Column(name = "ended_at")
    private OffsetDateTime endedAt;

    @Column(name = "last_chunk_seq")
    private Integer lastChunkSeq = 0;

    public CallSession() {}

    public CallSession(UUID operatorId, String scenarioFlag) {
        this.operatorId = operatorId;
        this.scenarioFlag = scenarioFlag;
        this.status = "ACTIVE";
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getClaimedIdentityId() { return claimedIdentityId; }
    public void setClaimedIdentityId(UUID id) { this.claimedIdentityId = id; }
    public UUID getOperatorId() { return operatorId; }
    public void setOperatorId(UUID id) { this.operatorId = id; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getScenarioFlag() { return scenarioFlag; }
    public void setScenarioFlag(String f) { this.scenarioFlag = f; }
    public Integer getFinalRiskScore() { return finalRiskScore; }
    public void setFinalRiskScore(Integer s) { this.finalRiskScore = s; }
    public String getFinalAction() { return finalAction; }
    public void setFinalAction(String a) { this.finalAction = a; }
    public OffsetDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(OffsetDateTime t) { this.startedAt = t; }
    public OffsetDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(OffsetDateTime t) { this.endedAt = t; }
    public Integer getLastChunkSeq() { return lastChunkSeq; }
    public void setLastChunkSeq(Integer s) { this.lastChunkSeq = s; }
}
