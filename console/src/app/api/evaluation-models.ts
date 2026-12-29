export interface EvaluationHeadline {
  staticAttackServed: number;
  adaptiveAttackServed: number;
  staticLegitRejected: number;
  adaptiveLegitRejected: number;
  falsePositiveMinutes: number;
  legitMinutes: number;
  recoveryMinutes: number;
}

export interface EvaluationProfile {
  name: string;
  attacker: boolean;
  clients: number;
  maliciousRequests: number;
  staticServed: number;
  adaptiveServed: number;
  meanDetectionDelay: number | null;
  neverDetected: number;
  legitRequests: number;
  staticRejected: number;
  adaptiveRejected: number;
  clientsRestricted: number;
  restrictedMinutes: number;
  falsePositiveMinutes: number;
  recoveryMinutes: number;
}

export interface EvaluationSection {
  title: string;
  headline: EvaluationHeadline;
  profiles: EvaluationProfile[];
  mistakeTriggers: Record<string, number>;
  recoveryTriggers: Record<string, number>;
}

export interface EvaluationResults {
  scenario: string;
  sections: EvaluationSection[];
}

export interface HistorySeed {
  title: string;
  staticAttackServed: number;
  adaptiveAttackServed: number;
  adaptiveLegitRejected: number;
  falsePositiveMinutes: number;
  legitMinutes: number;
  recoveryMinutes: number;
}

export interface HistoryIteration {
  id: number;
  change: string;
  seeds: HistorySeed[];
}

export interface EvaluationHistory {
  note: string;
  finalChange: string;
  iterations: HistoryIteration[];
}
