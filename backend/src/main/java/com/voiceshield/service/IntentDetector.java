package com.voiceshield.service;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

@Service
public class IntentDetector {

    private static final Map<String, List<Pattern>> SENSITIVE_PATTERNS = new LinkedHashMap<>();

    static {
        SENSITIVE_PATTERNS.put("URGENCY", List.of(
                Pattern.compile("\\b(hurry|urgent|asap|immediately|right now|no time|quickly)\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("\\b(late|dying|emergency|critical|life.?or.?death)\\b", Pattern.CASE_INSENSITIVE)
        ));
        SENSITIVE_PATTERNS.put("FINANCIAL", List.of(
                Pattern.compile("\\b(transfer|wire|send money|payment|account number|routing|swift|iban)\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("\\b(withdraw|deposit|credit card|debit|pin number|balance)\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("\\b(crypto|bitcoin|wallet|blockchain|defi)\\b", Pattern.CASE_INSENSITIVE)
        ));
        SENSITIVE_PATTERNS.put("AUTHORITY", List.of(
                Pattern.compile("\\b(irs|tax|police|fbi|arrest|warrant|court|judge)\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("\\b(government|federal|agency|investigation|subpoena)\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("\\b(suspend|revoke|terminate|deport)\\b", Pattern.CASE_INSENSITIVE)
        ));
        SENSITIVE_PATTERNS.put("ISOLATION", List.of(
                Pattern.compile("\\b(don.?t tell|keep.?quiet|secret|between.?us|confidential)\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("\\b(switch.?phone|go.?alone|don.?t.?use|hang.?up)\\b", Pattern.CASE_INSENSITIVE)
        ));
        SENSITIVE_PATTERNS.put("THREAT", List.of(
                Pattern.compile("\\b(threat|harm|hurt|kill|destroy|consequence)\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("\\b(you.?ll.?regret|last.?chance|no.?choice|forced)\\b", Pattern.CASE_INSENSITIVE)
        ));
    }

    public static class IntentResult {
        public Set<String> tags = new LinkedHashSet<>();
        public double severity;
        public List<String> matchedPatterns = new ArrayList<>();

        public IntentResult(Set<String> tags, double severity, List<String> matchedPatterns) {
            this.tags = tags;
            this.severity = severity;
            this.matchedPatterns = matchedPatterns;
        }
    }

    public IntentResult detect(String transcriptText) {
        if (transcriptText == null || transcriptText.isBlank()) {
            return new IntentResult(Set.of(), 0.0, List.of());
        }

        Set<String> tags = new LinkedHashSet<>();
        List<String> matched = new ArrayList<>();

        for (var entry : SENSITIVE_PATTERNS.entrySet()) {
            String category = entry.getKey();
            for (Pattern pattern : entry.getValue()) {
                if (pattern.matcher(transcriptText).find()) {
                    tags.add(category);
                    matched.add(category + ":" + pattern.pattern());
                    break;
                }
            }
        }

        // Severity: 0.0 if no tags, scales with count
        double severity = Math.min(1.0, tags.size() * 0.25);

        return new IntentResult(tags, severity, matched);
    }

    public boolean hasSensitiveIntent(IntentResult result) {
        return !result.tags.isEmpty();
    }
}
