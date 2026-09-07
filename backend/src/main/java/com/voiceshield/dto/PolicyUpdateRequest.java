package com.voiceshield.dto;

import java.util.Map;

public class PolicyUpdateRequest {
    private Map<String, Double> weights;
    private Map<String, Integer> thresholds;

    public Map<String, Double> getWeights() { return weights; }
    public void setWeights(Map<String, Double> weights) { this.weights = weights; }
    public Map<String, Integer> getThresholds() { return thresholds; }
    public void setThresholds(Map<String, Integer> thresholds) { this.thresholds = thresholds; }
}
