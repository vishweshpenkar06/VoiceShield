'use client'
import { Activity, AlertTriangle, Check, CircleStop, LockKeyhole, Pause, Play, Radio, ShieldCheck, SquareTerminal, TriangleAlert, UserRoundCheck, X, Zap } from 'lucide-react'
import { Badge } from '@/components/ui/badge'; import { Button } from '@/components/ui/button'; import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'; import { Progress } from '@/components/ui/progress'; import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'; import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { scenarios, MODEL_VERSIONS, type PolicyState, type ScenarioId } from '@/lib/simulation-engine'; import { useVoiceShieldSession } from '@/hooks/use-voice-shield-session'
import { AuthGuard } from './auth-guard'
import { useEffect, useRef, useState } from 'react'

const signal = (policy: PolicyState) => ({ ALLOW: 'allow', MONITOR: 'monitor', WARN: 'warn', VERIFY: 'verify', BLOCK: 'block' }[policy])

/* ── Risk Score Ring ── */
function RiskGauge({ score, policy, raw }: { score: number; policy: PolicyState; raw: number }) {
  const radius = 54
  const circumference = 2 * Math.PI * radius
  const offset = circumference - (score / 100) * circumference
  const color = score >= 80 ? 'var(--risk-critical)' : score >= 60 ? 'var(--risk-high)' : score >= 40 ? 'var(--risk-elevated)' : score >= 20 ? 'var(--risk-guarded)' : 'var(--risk-low)'
  const prevScore = useRef(score)
  const [pulse, setPulse] = useState(false)

  useEffect(() => {
    if (score !== prevScore.current) {
      setPulse(true)
      const t = setTimeout(() => setPulse(false), 600)
      prevScore.current = score
      return () => clearTimeout(t)
    }
  }, [score])

  return (
    <div style={{ position: 'relative', width: 140, height: 140 }}>
      <svg width="140" height="140" viewBox="0 0 140 140">
        <circle cx="70" cy="70" r={radius} fill="none" stroke="var(--border)" strokeWidth="5" />
        <circle
          cx="70" cy="70" r={radius} fill="none"
          stroke={color}
          strokeWidth="5"
          strokeLinecap="butt"
          strokeDasharray={circumference}
          strokeDashoffset={offset}
          style={{
            transition: 'stroke-dashoffset 500ms cubic-bezier(0.16, 1, 0.3, 1), stroke 300ms ease',
            transform: 'rotate(-90deg)',
            transformOrigin: '50% 50%',
            filter: pulse ? `drop-shadow(0 0 8px ${color})` : 'none',
          }}
        />
      </svg>
      <div style={{
        position: 'absolute', inset: 0,
        display: 'flex', flexDirection: 'column',
        alignItems: 'center', justifyContent: 'center',
      }}>
        <span className="t-data-lg" style={{ color, transition: 'color 300ms ease' }}>{score}</span>
        <span className="t-micro" style={{ color: 'var(--muted-dim)', marginTop: 2 }}>RISK</span>
      </div>
    </div>
  )
}

/* ── Header ── */
function HeaderStrip({ s }: { s: ReturnType<typeof useVoiceShieldSession> }) {
  return (
    <header className="header-strip">
      <div className="brand">
        <ShieldCheck />
        <strong>VOICESHIELD <small>// SIH26104</small></strong>
      </div>
      <Badge className="core-badge"><i /> AI CORE: ONLINE</Badge>
      <label className="operator-id">
        OPERATOR <input value={s.operatorId} onChange={e => s.setOperatorId(e.target.value)} aria-label="Operator ID" />
      </label>
      <div className="scenario-triggers">
        {scenarios.map((x, i) => (
          <button key={x.id} className={x.id === s.scenarioId ? 'selected' : ''} onClick={() => s.switchScenario(x.id as ScenarioId)}>
            S{i + 1} · {x.label}
          </button>
        ))}
      </div>
    </header>
  )
}

/* ── Threat Banner ── */
function ThreatBanner({ s }: { s: ReturnType<typeof useVoiceShieldSession> }) {
  const level = s.locked ? 'critical' : signal(s.policy)
  return (
    <section className={`threat-banner ${level}`} aria-live="polimate">
      <div>
        <span className="eyebrow">
          <TriangleAlert /> THREAT ASSESSMENT / {s.running ? 'STREAM ACTIVE' : 'IDLE'}
        </span>
        <h1>
          {s.locked ? 'CALL LOCKED — VERIFICATION FAILED'
            : s.policy === 'BLOCK' ? 'Synthetic voice likely'
            : s.policy === 'VERIFY' ? 'Verify before taking action'
            : 'Voice stream ready'}
        </h1>
        <p>{s.scenario.caller} · {s.scenario.source} · {s.scenario.request}</p>
      </div>
      <div className="score-pair">
        <div>
          <small>RAW SCORE</small>
          <b style={{ color: s.raw >= 60 ? 'var(--risk-high)' : s.raw >= 40 ? 'var(--risk-elevated)' : 'var(--risk-low)' }}>{s.raw}</b>
        </div>
        <div>
          <small>EWMA α 0.40</small>
          <b>{s.score}</b>
        </div>
        <Badge className={`policy-badge ${level}`}>{s.policy}</Badge>
      </div>
      <div className="model-row">
        {MODEL_VERSIONS.map(m => <Badge variant="outline" key={m}>{m}</Badge>)}
      </div>
    </section>
  )
}

/* ── Call Terminal ── */
function CallTerminal({ s }: { s: ReturnType<typeof useVoiceShieldSession> }) {
  return (
    <section className="panel terminal">
      <div className="panel-head">
        <div>
          <span className="eyebrow"><Radio /> OPERATIONAL PANEL</span>
          <h2>Call terminal</h2>
        </div>
        <Badge variant="outline">{s.running ? (s.paused ? 'PAUSED' : '16kHz · LIVE') : 'READY'}</Badge>
      </div>
      <div className="terminal-meta">
        <span>SESSION <b>VS-{s.scenario.id.toUpperCase()}-{String(s.tick).padStart(4, '0')}</b></span>
        <span>LANGUAGE <b>{s.scenario.language}</b></span>
        <span>RETENTION <b>FEATURES ONLY</b></span>
      </div>
      <div className="scope">
        <div className="scope-grid" />
        <svg viewBox="0 0 600 120" preserveAspectRatio="none">
          <polyline points={Array.from({ length: 30 }, (_, i) => `${i * 20},${60 + Math.sin(i * .9 + s.tick) * 22 + (i % 3) * 7}`).join(' ')} />
        </svg>
        <span>OSCILLOSCOPE · LIVE AUDIO FRAME</span>
      </div>
      <div className="transcript">
        <div className="transcript-top">
          <span>RUNNING STT TRANSCRIPT</span>
          <b>CONF 98.2%</b>
        </div>
        <p><time>[{String(s.tick * 2).padStart(2, '0')}s]</time> {s.scenario.transcript}</p>
      </div>
      <div className="pipeline">
        {['CAPTURE', 'SPECTRAL', 'PROSODY', 'SPEAKER ID', 'CONTEXT'].map(x => (
          <span key={x} className={s.running && !s.paused ? 'done' : ''}><i />{x}</span>
        ))}
      </div>
      <div className="terminal-actions">
        <Button onClick={s.start} disabled={s.running && !s.locked}><Play data-icon="inline-start" /> START</Button>
        <Button variant="outline" onClick={s.pause} disabled={!s.running || s.locked}>
          {s.paused ? <Play data-icon="inline-start" /> : <Pause data-icon="inline-start" />}{s.paused ? 'RESUME' : 'PAUSE'}
        </Button>
        <Button variant="outline" onClick={s.flag}><AlertTriangle data-icon="inline-start" /> FLAG</Button>
        <Button variant="destructive" onClick={s.stop} disabled={!s.running}><CircleStop data-icon="inline-start" /> STOP</Button>
      </div>
    </section>
  )
}

/* ── Risk Factors ── */
function RiskFactors({ s }: { s: ReturnType<typeof useVoiceShieldSession> }) {
  return (
    <section className="panel factors">
      <div className="panel-head">
        <div>
          <span className="eyebrow"><Zap /> ANALYTICAL PANEL</span>
          <h2>Explainable AI</h2>
        </div>
        <Badge variant="outline">WEIGHTED FUSION</Badge>
      </div>
      <div className="factor-list">
        {s.factors.map(f => (
          <div className="factor" key={f.label}>
            <div>
              <span>{f.label}</span>
              <b>{f.value}<small>/100 · {f.weight}%</small></b>
            </div>
            <Progress value={f.value} className={`progress-${signal(s.policy)}`} />
            <small>{f.note}</small>
          </div>
        ))}
      </div>
      <div className="action-box">
        <div>
          <span className="eyebrow"><UserRoundCheck /> RESPONSE POLICY</span>
          <strong>{s.policy === 'VERIFY' || s.policy === 'BLOCK' ? 'Secondary verification required' : 'Continue monitoring'}</strong>
          <p>Callback or OTP must confirm the caller before sensitive action.</p>
        </div>
        <div className="action-buttons">
          <Button onClick={() => { s.setModalMethod('CALLBACK'); s.start(); }} disabled={s.locked}>SIMULATE CALLBACK</Button>
          <Button variant="outline" onClick={() => { s.setModalMethod('OTP'); s.start(); }} disabled={s.locked}>SIMULATE OTP</Button>
        </div>
      </div>
    </section>
  )
}

/* ── Incident Log ── */
function IncidentLog({ s }: { s: ReturnType<typeof useVoiceShieldSession> }) {
  return (
    <section className="panel incidents">
      <div className="panel-head">
        <div>
          <span className="eyebrow"><SquareTerminal /> AUDIT TRAIL</span>
          <h2>Incident log</h2>
        </div>
        <Badge variant="outline">{s.incidents.length} RECORDS</Badge>
      </div>
      <Table>
        <TableHeader>
          <TableRow>
            <TableHead>TIME / ID</TableHead>
            <TableHead>TRIGGER</TableHead>
            <TableHead>METHOD</TableHead>
            <TableHead>RESULT</TableHead>
            <TableHead>RESOLVED</TableHead>
            <TableHead>MODEL SNAPSHOT</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {s.incidents.map(x => (
            <TableRow key={x.id}>
              <TableCell><b>{x.time}</b><small>{x.id}</small></TableCell>
              <TableCell><Badge className={`policy-badge ${signal(x.trigger)}`}>{x.trigger}</Badge></TableCell>
              <TableCell>{x.method}</TableCell>
              <TableCell>{x.result}</TableCell>
              <TableCell>{x.resolved}</TableCell>
              <TableCell className="model-cell">{x.models}</TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
      {!s.incidents.length && <div className="empty">No incidents yet. Start the stream to begin the append-only audit trail.</div>}
    </section>
  )
}

/* ── Main Page ── */
export default function Page() { return <AuthGuard><PageContent /></AuthGuard> }

function PageContent() {
  const s = useVoiceShieldSession()
  return (
    <main className="console">
      <HeaderStrip s={s} />
      <div className="content">
        <ThreatBanner s={s} />
        <div style={{ display: 'flex', justifyContent: 'center', padding: '8px 0' }}>
          <RiskGauge score={s.score} policy={s.policy} raw={s.raw} />
        </div>
        <Tabs defaultValue="monitor">
          <TabsList>
            <TabsTrigger value="monitor">LIVE MONITOR</TabsTrigger>
            <TabsTrigger value="incidents">INCIDENT LOG ({s.incidents.length})</TabsTrigger>
            <TabsTrigger value="models">MODEL INFO</TabsTrigger>
          </TabsList>
          <TabsContent value="monitor">
            <div className="three-pane">
              <CallTerminal s={s} />
              <RiskFactors s={s} />
            </div>
          </TabsContent>
          <TabsContent value="incidents">
            <IncidentLog s={s} />
          </TabsContent>
          <TabsContent value="models">
            <section className="panel model-info">
              <h2>Model and privacy contract</h2>
              <p style={{ color: 'var(--muted)', fontSize: 12, margin: '8px 0 16px' }}>
                Local demonstration seam for acoustic artifact detection, speaker consistency, replay analysis, social-engineering intent, and contextual risk. Production inference can replace the deterministic engine without changing the operator surface.
              </p>
              <div className="model-grid">
                {MODEL_VERSIONS.map(m => (
                  <div key={m}>
                    <Badge variant="outline">READY</Badge>
                    <strong>{m}</strong>
                    <span>Feature extraction · edge-ready · no raw audio retained</span>
                  </div>
                ))}
              </div>
            </section>
          </TabsContent>
        </Tabs>
      </div>
      <Dialog open={s.modal} onOpenChange={s.setModal}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Secondary verification required</DialogTitle>
            <DialogDescription>
              Risk crossed the automatic verification threshold. Confirm {s.scenario.caller} through a trusted channel before releasing this workflow.
            </DialogDescription>
          </DialogHeader>
          <div className="dialog-facts">
            <span>REQUEST<strong>{s.scenario.request}</strong></span>
            <span>METHOD<strong>{s.modalMethod}</strong></span>
          </div>
          <DialogFooter>
            <Button variant="destructive" onClick={() => s.verify('FAIL')}><X data-icon="inline-start" /> FAIL · BLOCK</Button>
            <Button onClick={() => s.verify('PASS')}><Check data-icon="inline-start" /> PASS · RELEASE</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </main>
  )
}
