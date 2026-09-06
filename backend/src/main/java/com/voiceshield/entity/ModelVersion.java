package com.voiceshield.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "model_versions")
public class ModelVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String task;

    @Column(nullable = false)
    private String version;

    @Column(name = "checkpoint_ref")
    private String checkpointRef;

    @Column(name = "eval_metrics", columnDefinition = "jsonb")
    private String evalMetrics;

    @Column(name = "calibrated_at")
    private OffsetDateTime calibratedAt;

    public ModelVersion() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String n) { this.name = n; }
    public String getTask() { return task; }
    public void setTask(String t) { this.task = t; }
    public String getVersion() { return version; }
    public void setVersion(String v) { this.version = v; }
    public String getCheckpointRef() { return checkpointRef; }
    public void setCheckpointRef(String r) { this.checkpointRef = r; }
    public String getEvalMetrics() { return evalMetrics; }
    public void setEvalMetrics(String m) { this.evalMetrics = m; }
    public OffsetDateTime getCalibratedAt() { return calibratedAt; }
    public void setCalibratedAt(OffsetDateTime t) { this.calibratedAt = t; }
}
