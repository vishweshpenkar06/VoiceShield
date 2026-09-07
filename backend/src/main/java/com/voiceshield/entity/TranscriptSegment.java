package com.voiceshield.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "transcript_segments")
public class TranscriptSegment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "call_id", nullable = false)
    private UUID callId;

    @Column(name = "start_ts")
    private Double startTs;

    @Column(name = "end_ts")
    private Double endTs;

    private String text;

    private String language;

    private Double confidence;

    @Column(name = "chunk_seq")
    private Integer chunkSeq;

    public TranscriptSegment() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getCallId() { return callId; }
    public void setCallId(UUID callId) { this.callId = callId; }
    public Double getStartTs() { return startTs; }
    public void setStartTs(Double t) { this.startTs = t; }
    public Double getEndTs() { return endTs; }
    public void setEndTs(Double t) { this.endTs = t; }
    public String getText() { return text; }
    public void setText(String t) { this.text = t; }
    public String getLanguage() { return language; }
    public void setLanguage(String l) { this.language = l; }
    public Double getConfidence() { return confidence; }
    public void setConfidence(Double c) { this.confidence = c; }
    public Integer getChunkSeq() { return chunkSeq; }
    public void setChunkSeq(Integer s) { this.chunkSeq = s; }
}
