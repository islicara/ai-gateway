import type { components } from './schema';

type Schemas = components['schemas'];

export type ClientSummary = Required<Schemas['ClientSummary']>;
export type ClientResponse = Required<Schemas['ClientResponse']>;
export type PlanResponse = Required<Schemas['PlanResponse']>;
export type IssuedKey = Required<Schemas['IssuedKeyResponse']>;
export type KeySummary = Required<Omit<Schemas['KeySummary'], 'revokedAt'>> & {
  revokedAt?: string | null;
};
export type ClientPage = Required<Omit<Schemas['ClientPageResponse'], 'items'>> & {
  items: ClientSummary[];
};
export type MinuteStats = Required<Schemas['MinuteStats']>;
export type ScoreEntry = Required<Schemas['ScoreEntry']>;
export type LimitView = Required<Omit<Schemas['LimitView'], 'score' | 'minute' | 'action'>> & {
  score: number | null;
  minute: number | null;
  action: string | null;
};
export type RestrictedClient = Required<Schemas['RestrictedClient']>;
export type Overview = Required<Omit<Schemas['OverviewResponse'], 'restrictedClients'>> & {
  restrictedClients: RestrictedClient[];
};
