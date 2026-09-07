-- Seed default policy with masterplan weights and thresholds
INSERT INTO policies (id, version, weights, thresholds, is_active, created_at) VALUES (
  'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11',
  1,
  '{"synthetic": 0.30, "identity": 0.25, "replay": 0.15, "intent": 0.20, "context": 0.10}'::jsonb,
  '{"allow": 20, "monitor": 40, "warn": 60, "verify": 80}'::jsonb,
  true,
  now()
);

-- Seed a default admin user (password: admin123 - bcrypt hash)
INSERT INTO users (id, email, password_hash, role, created_at) VALUES (
  'b1eebc99-9c0b-4ef8-bb6d-6bb9bd380a22',
  'admin@voiceshield.local',
  '$2b$12$XU9nRkSRB0HTh3pRgcV1KeXU9dp1TPg8pQNwS4SN/sNB4zQ4Hd2kq',
  'admin',
  now()
);

-- Seed a default operator user (password: operator123 - bcrypt hash)
INSERT INTO users (id, email, password_hash, role, created_at) VALUES (
  'c2eebc99-9c0b-4ef8-bb6d-6bb9bd380a33',
  'operator@voiceshield.local',
  '$2b$12$0Xd7pILBy.eHaixznl8eaeD6ALiCDfQFiw9ULTDWzXfV67kCgIspC',
  'operator',
  now()
);

-- Seed model versions
INSERT INTO model_versions (id, name, task, version, checkpoint_ref, eval_metrics, calibrated_at) VALUES
  ('d3eebc99-9c0b-4ef8-bb6d-6bb9bd380a44', 'RawNet2', 'anti-spoof', 'v1.0', 'asvspoof2019-la', '{"eer": 0.085}'::jsonb, now()),
  ('e4eebc99-9c0b-4ef8-bb6d-6bb9bd380a55', 'ECAPA-TDNN', 'speaker-verify', 'v1.0', 'voxceleb', '{"eer": 0.052}'::jsonb, now()),
  ('f5eebc99-9c0b-4ef8-bb6d-6bb9bd380a66', 'faster-whisper', 'stt', 'medium', 'openai/whisper-medium', '{}'::jsonb, now());
