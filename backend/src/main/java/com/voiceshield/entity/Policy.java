package com.voiceshield.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "policies")
public class Policy {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private Integer version;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String weights;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String thresholds;

    @Column(name = "is_active")
    private Boolean isActive = false;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at")
    private OffsetDateTime createdAt = OffsetDateTime.now();

    @Column(name = "retain_evidence_audio")
    private Boolean retainEvidenceAudio = true;

    @Column(name = "evidence_retention_days")
    private Integer evidenceRetentionDays = 90;

    public Policy() {}

    public Policy(Integer version, String weights, String thresholds) {
        this.version = version;
        this.weights = weights;
        this.thresholds = thresholds;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer v) { this.version = v; }
    public String getWeights() { return weights; }
    public void setWeights(String w) { this.weights = w; }
    public String getThresholds() { return thresholds; }
    public void setThresholds(String t) { this.thresholds = t; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean a) { this.isActive = a; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID id) { this.createdBy = id; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime t) { this.createdAt = t; }
    public Boolean getRetainEvidenceAudio() { return retainEvidenceAudio; }
    public void setRetainEvidenceAudio(Boolean r) { this.retainEvidenceAudio = r; }
    public Integer getEvidenceRetentionDays() { return evidenceRetentionDays; }
    public void setEvidenceRetentionDays(Integer d) { this.evidenceRetentionDays = d; }
}
