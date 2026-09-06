package com.voiceshield.entity;

import jakarta.persistence.*;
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

    @Column(nullable = false, columnDefinition = "jsonb")
    private String weights;

    @Column(nullable = false, columnDefinition = "jsonb")
    private String thresholds;

    @Column(name = "is_active")
    private Boolean isActive = false;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at")
    private OffsetDateTime createdAt = OffsetDateTime.now();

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
}
