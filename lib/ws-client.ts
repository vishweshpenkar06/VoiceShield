import { Client, type IMessage } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

const WS_URL = process.env.NEXT_PUBLIC_WS_URL || 'http://localhost:8080/ws';

type RiskCallback = (data: {
  riskScore: number;
  riskScoreSmoothed: number;
  riskLevel: string;
  policyAction: string;
  degraded: boolean;
}) => void;

type TranscriptCallback = (data: {
  chunkSeq: number;
  text: string;
  language: string;
  confidence: number;
}) => void;

type AlertCallback = (data: {
  policyAction: string;
  riskScore: number;
  riskScoreSmoothed: number;
  degraded: boolean;
}) => void;

let client: Client | null = null;
let connected = false;

function getClient(): Client {
  if (!client) {
    client = new Client({
      webSocketFactory: () => new SockJS(WS_URL),
      reconnectDelay: 3000,
      heartbeatIncoming: 4000,
      heartbeatOutgoing: 4000,
      onConnect: () => {
        connected = true;
      },
      onDisconnect: () => {
        connected = false;
      },
      onStompError: (frame) => {
        console.error('STOMP error:', frame.headers['message']);
        connected = false;
      },
    });
  }
  return client;
}

export function connectWs() {
  const c = getClient();
  if (!c.active) {
    c.activate();
  }
}

export function subscribeToCall(
  callId: string,
  onRisk: RiskCallback,
  onTranscript: TranscriptCallback,
  onAlert: AlertCallback
): () => void {
  const c = getClient();
  if (!c.active) {
    c.activate();
  }

  const riskSub = c.subscribe(`/topic/calls/${callId}/risk`, (msg: IMessage) => {
    try {
      const data = JSON.parse(msg.body);
      onRisk(data);
    } catch (e) {
      console.error('Failed to parse risk message:', e);
    }
  });

  const transcriptSub = c.subscribe(`/topic/calls/${callId}/transcript`, (msg: IMessage) => {
    try {
      const data = JSON.parse(msg.body);
      onTranscript(data);
    } catch (e) {
      console.error('Failed to parse transcript message:', e);
    }
  });

  const alertSub = c.subscribe(`/topic/calls/${callId}/alert`, (msg: IMessage) => {
    try {
      const data = JSON.parse(msg.body);
      onAlert(data);
    } catch (e) {
      console.error('Failed to parse alert message:', e);
    }
  });

  return () => {
    riskSub.unsubscribe();
    transcriptSub.unsubscribe();
    alertSub.unsubscribe();
  };
}

export function disconnectWs() {
  if (client) {
    client.deactivate();
    connected = false;
  }
}
