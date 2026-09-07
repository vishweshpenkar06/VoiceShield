package com.voiceshield.dto;

public class CallResponse {
    private String callId;

    public CallResponse() {}
    public CallResponse(String callId) { this.callId = callId; }

    public String getCallId() { return callId; }
    public void setCallId(String callId) { this.callId = callId; }
}
