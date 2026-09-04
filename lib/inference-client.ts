export type InferenceFrame = { sessionId:string; language:string; audioFeatures:Record<string,number>; timestamp:number }
export type InferenceResult = { syntheticVoiceRisk:number; speakerMismatch:number; replayRisk:number; intentRisk:number; contextRisk:number; confidence:number; modelVersion:string }
/** Production seam: the demo deliberately uses local deterministic frames and never transmits raw audio. */
export interface VoiceInferenceClient { analyze(frame:InferenceFrame): Promise<InferenceResult> }
export const localInferencePolicy = { retention:'FEATURES_ONLY', execution:'EDGE_READY', rawAudioStored:false } as const
