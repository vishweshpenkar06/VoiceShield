package com.voiceshield.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "incidents")
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "call_id", nullable = false)
    private UUID callId;

    private String severity;

    @Column(nullable = false)
    private String status = "OPEN";

    private String reason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "risk_snapshot", columnDefinition = "jsonb")
    private String riskSnapshot;

    @Column(name = "created_at")
    private OffsetDateTime createdAt = OffsetDateTime.now();

    private String resolution;

    public Incident() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getCallId() { return callId; }
    public void setCallId(UUID callId) { this.callId = callId; }
    public String getSeverity() { return severity; }
    public void setSeverity(String s) { this.severity = s; }
    public String getStatus() { return status; }
    public void setStatus(String s) { this.status = s; }
    public String getReason() { return reason; }
    public void setReason(String r) { this.reason = r; }
    public String getRiskSnapshot() { return riskSnapshot; }
    public void setRiskSnapshot(String r) { this.riskSnapshot = r; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime t) { this.createdAt = t; }
    public String getResolution() { return resolution; }
    public void setResolution(String r) { this.resolution = r; }
}
