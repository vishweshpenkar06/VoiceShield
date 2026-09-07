package com.voiceshield.dto;

import java.util.Map;

public class PolicyResponse {
    private String id;
    private int version;
    private Map<String, Double> weights;
    private Map<String, Integer> thresholds;
    private boolean isActive;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public Map<String, Double> getWeights() { return weights; }
    public void setWeights(Map<String, Double> weights) { this.weights = weights; }
    public Map<String, Integer> getThresholds() { return thresholds; }
    public void setThresholds(Map<String, Integer> thresholds) { this.thresholds = thresholds; }
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
