package com.voiceshield.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "risk_assessments")
public class RiskAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "call_id", nullable = false)
    private UUID callId;

    private OffsetDateTime ts = OffsetDateTime.now();

    @Column(name = "risk_score")
    private Integer riskScore;

    @Column(name = "risk_score_smoothed")
    private Integer riskScoreSmoothed;

    @Column(name = "risk_level")
    private String riskLevel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String factors;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "model_versions", nullable = false, columnDefinition = "jsonb")
    private String modelVersions;

    public RiskAssessment() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getCallId() { return callId; }
    public void setCallId(UUID callId) { this.callId = callId; }
    public OffsetDateTime getTs() { return ts; }
    public void setTs(OffsetDateTime ts) { this.ts = ts; }
    public Integer getRiskScore() { return riskScore; }
    public void setRiskScore(Integer s) { this.riskScore = s; }
    public Integer getRiskScoreSmoothed() { return riskScoreSmoothed; }
    public void setRiskScoreSmoothed(Integer s) { this.riskScoreSmoothed = s; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String l) { this.riskLevel = l; }
    public String getFactors() { return factors; }
    public void setFactors(String f) { this.factors = f; }
    public String getModelVersions() { return modelVersions; }
    public void setModelVersions(String m) { this.modelVersions = m; }
}
