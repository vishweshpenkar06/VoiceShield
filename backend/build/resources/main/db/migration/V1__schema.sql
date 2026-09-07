CREATE TABLE users (
  id UUID PRIMARY KEY,
  email TEXT UNIQUE NOT NULL,
  password_hash TEXT NOT NULL,
  role TEXT NOT NULL,
  created_at TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE voice_profiles (
  id UUID PRIMARY KEY,
  identity_name TEXT NOT NULL,
  embedding FLOAT8[] NOT NULL,
  embedding_model_version TEXT NOT NULL,
  created_at TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE call_sessions (
  id UUID PRIMARY KEY,
  claimed_identity_id UUID REFERENCES voice_profiles(id),
  operator_id UUID REFERENCES users(id),
  status TEXT NOT NULL,
  scenario_flag TEXT DEFAULT 'STANDARD',
  final_risk_score INT,
  final_action TEXT,
  started_at TIMESTAMPTZ DEFAULT now(),
  ended_at TIMESTAMPTZ
);

CREATE TABLE risk_assessments (
  id UUID PRIMARY KEY,
  call_id UUID REFERENCES call_sessions(id),
  ts TIMESTAMPTZ DEFAULT now(),
  risk_score INT,
  risk_score_smoothed INT,
  risk_level TEXT,
  factors JSONB NOT NULL,
  model_versions JSONB NOT NULL
);

CREATE TABLE transcript_segments (
  id UUID PRIMARY KEY,
  call_id UUID REFERENCES call_sessions(id),
  start_ts FLOAT,
  end_ts FLOAT,
  text TEXT,
  language TEXT,
  confidence FLOAT
);

CREATE TABLE incidents (
  id UUID PRIMARY KEY,
  call_id UUID REFERENCES call_sessions(id),
  severity TEXT,
  status TEXT DEFAULT 'OPEN',
  reason TEXT,
  risk_snapshot JSONB,
  created_at TIMESTAMPTZ DEFAULT now(),
  resolution TEXT
);

CREATE TABLE policies (
  id UUID PRIMARY KEY,
  version INT NOT NULL,
  weights JSONB NOT NULL,
  thresholds JSONB NOT NULL,
  is_active BOOLEAN DEFAULT false,
  created_by UUID REFERENCES users(id),
  created_at TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE model_versions (
  id UUID PRIMARY KEY,
  name TEXT NOT NULL,
  task TEXT NOT NULL,
  version TEXT NOT NULL,
  checkpoint_ref TEXT,
  eval_metrics JSONB,
  calibrated_at TIMESTAMPTZ
);

CREATE TABLE audit_events (
  id UUID PRIMARY KEY,
  actor_id UUID,
  action TEXT,
  resource TEXT,
  result TEXT,
  call_id UUID,
  ts TIMESTAMPTZ DEFAULT now()
);
