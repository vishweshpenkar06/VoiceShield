package com.voiceshield.dto;

public class CallCreateRequest {
    private String claimedIdentityId;
    private String operatorId;
    private String scenarioFlag;

    public String getClaimedIdentityId() { return claimedIdentityId; }
    public void setClaimedIdentityId(String id) { this.claimedIdentityId = id; }
    public String getOperatorId() { return operatorId; }
    public void setOperatorId(String id) { this.operatorId = id; }
    public String getScenarioFlag() { return scenarioFlag; }
    public void setScenarioFlag(String f) { this.scenarioFlag = f; }
}
