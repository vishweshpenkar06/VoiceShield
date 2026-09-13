-- Add retention configuration to policies table
ALTER TABLE policies ADD COLUMN IF NOT EXISTS retain_evidence_audio BOOLEAN DEFAULT true;
ALTER TABLE policies ADD COLUMN IF NOT EXISTS evidence_retention_days INTEGER DEFAULT 90;
