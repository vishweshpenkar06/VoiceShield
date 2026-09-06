package com.voiceshield.entity;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "audit_events")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "actor_id")
    private UUID actorId;

    private String action;

    private String resource;

    private String result;

    @Column(name = "call_id")
    private UUID callId;

    private OffsetDateTime ts = OffsetDateTime.now();

    public AuditEvent() {}

    public AuditEvent(UUID actorId, String action, String resource, String result, UUID callId) {
        this.actorId = actorId;
        this.action = action;
        this.resource = resource;
        this.result = result;
        this.callId = callId;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getActorId() { return actorId; }
    public void setActorId(UUID id) { this.actorId = id; }
    public String getAction() { return action; }
    public void setAction(String a) { this.action = a; }
    public String getResource() { return resource; }
    public void setResource(String r) { this.resource = r; }
    public String getResult() { return result; }
    public void setResult(String r) { this.result = r; }
    public UUID getCallId() { return callId; }
    public void setCallId(UUID id) { this.callId = id; }
    public OffsetDateTime getTs() { return ts; }
    public void setTs(OffsetDateTime t) { this.ts = t; }
}
