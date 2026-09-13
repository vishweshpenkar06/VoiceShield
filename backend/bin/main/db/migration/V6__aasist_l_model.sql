-- Phase 5: Replace RawNet2 placeholder with real AASIST-L checkpoint
UPDATE model_versions
SET name = 'AASIST-L',
    version = 'v1',
    checkpoint_ref = 'SpeechAntiSpoofingBenchmarks/AASIST-L',
    eval_metrics = '{"eer": 0.0083, "precision": 0.9917, "recall": 0.9917}'::jsonb
WHERE name = 'RawNet2';
