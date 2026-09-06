package com.voiceshield.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "voice_profiles")
public class VoiceProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "identity_name", nullable = false)
    private String identityName;

    @Column(nullable = false, columnDefinition = "double precision[]")
    private double[] embedding;

    @Column(name = "embedding_model_version", nullable = false)
    private String embeddingModelVersion;

    @Column(name = "created_at")
    private OffsetDateTime createdAt = OffsetDateTime.now();

    public VoiceProfile() {}

    public VoiceProfile(String identityName, double[] embedding, String embeddingModelVersion) {
        this.identityName = identityName;
        this.embedding = embedding;
        this.embeddingModelVersion = embeddingModelVersion;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getIdentityName() { return identityName; }
    public void setIdentityName(String identityName) { this.identityName = identityName; }
    public double[] getEmbedding() { return embedding; }
    public void setEmbedding(double[] embedding) { this.embedding = embedding; }
    public String getEmbeddingModelVersion() { return embeddingModelVersion; }
    public void setEmbeddingModelVersion(String v) { this.embeddingModelVersion = v; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }
}
