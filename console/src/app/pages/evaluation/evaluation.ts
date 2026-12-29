import { PercentPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { EvaluationApi } from '../../api/evaluation-api';
import {
  EvaluationHistory,
  EvaluationProfile,
  EvaluationResults,
  EvaluationSection,
} from '../../api/evaluation-models';

interface HistoryRow {
  iteration: number;
  change: string;
  title: string;
  staticAttackServed: number;
  adaptiveAttackServed: number;
  adaptiveLegitRejected: number;
  falsePositiveMinutes: number;
  legitMinutes: number;
  recoveryMinutes: number;
}

interface TriggerRow {
  feature: string;
  mistakes: number;
  recovery: number;
}

@Component({
  selector: 'app-evaluation',
  imports: [PercentPipe],
  template: `
    <h1 class="text-lg font-semibold text-slate-900">Evaluation</h1>
    <p class="mt-1 text-sm text-slate-600">
      Results of the simulated evaluation of the adaptive limiter. The traffic is synthetic and demand does
      not react to limits.
    </p>

    @if (error(); as message) {
      <p role="alert" class="mt-4 text-sm text-red-700">{{ message }}</p>
    }

    @if (results(); as data) {
      <p class="mt-3 text-sm text-slate-700">{{ data.scenario }}</p>

      @for (section of data.sections; track section.title) {
        <h2 class="mt-8 text-base font-semibold text-slate-900">{{ section.title }}</h2>

        <div class="mt-2 overflow-x-auto rounded-lg bg-white shadow">
          <table class="w-full text-left text-sm">
            <thead class="border-b border-slate-200 text-slate-600">
              <tr>
                <th class="px-4 py-2 font-medium">Metric</th>
                <th class="px-4 py-2 font-medium">Static limiter</th>
                <th class="px-4 py-2 font-medium">Adaptive limiter</th>
              </tr>
            </thead>
            <tbody>
              <tr class="border-b border-slate-100">
                <td class="px-4 py-2">Attack requests served</td>
                <td class="px-4 py-2">{{ section.headline.staticAttackServed | percent: '1.1-1' }}</td>
                <td class="px-4 py-2">{{ section.headline.adaptiveAttackServed | percent: '1.1-1' }}</td>
              </tr>
              <tr class="border-b border-slate-100">
                <td class="px-4 py-2">Legitimate requests rejected</td>
                <td class="px-4 py-2">{{ section.headline.staticLegitRejected | percent: '1.1-1' }}</td>
                <td class="px-4 py-2">{{ section.headline.adaptiveLegitRejected | percent: '1.1-1' }}</td>
              </tr>
              <tr class="border-b border-slate-100">
                <td class="px-4 py-2">Legitimate client-minutes restricted by mistake</td>
                <td class="px-4 py-2">n/a</td>
                <td class="px-4 py-2">
                  {{ section.headline.falsePositiveMinutes }} of {{ section.headline.legitMinutes }}
                </td>
              </tr>
              <tr>
                <td class="px-4 py-2">Restricted minutes after an attack ended</td>
                <td class="px-4 py-2">n/a</td>
                <td class="px-4 py-2">{{ section.headline.recoveryMinutes }}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <h3 class="mt-4 text-sm font-medium text-slate-700">Attacker profiles</h3>
        <div class="mt-2 overflow-x-auto rounded-lg bg-white shadow">
          <table class="w-full text-left text-sm">
            <thead class="border-b border-slate-200 text-slate-600">
              <tr>
                <th class="px-4 py-2 font-medium">Profile</th>
                <th class="px-4 py-2 font-medium">Attack requests</th>
                <th class="px-4 py-2 font-medium">Served (static)</th>
                <th class="px-4 py-2 font-medium">Served (adaptive)</th>
                <th class="px-4 py-2 font-medium">Mean detection delay</th>
                <th class="px-4 py-2 font-medium">Never detected</th>
              </tr>
            </thead>
            <tbody>
              @for (row of attackers(section); track row.name) {
                <tr class="border-b border-slate-100">
                  <td class="px-4 py-2">{{ row.name }}</td>
                  <td class="px-4 py-2">{{ row.maliciousRequests }}</td>
                  <td class="px-4 py-2">{{ row.staticServed | percent: '1.1-1' }}</td>
                  <td class="px-4 py-2">{{ row.adaptiveServed | percent: '1.1-1' }}</td>
                  <td class="px-4 py-2">{{ delay(row.meanDetectionDelay) }}</td>
                  <td class="px-4 py-2">{{ row.neverDetected }} of {{ row.clients }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>

        <h3 class="mt-4 text-sm font-medium text-slate-700">Legitimate profiles</h3>
        <div class="mt-2 overflow-x-auto rounded-lg bg-white shadow">
          <table class="w-full text-left text-sm">
            <thead class="border-b border-slate-200 text-slate-600">
              <tr>
                <th class="px-4 py-2 font-medium">Profile</th>
                <th class="px-4 py-2 font-medium">Requests</th>
                <th class="px-4 py-2 font-medium">Rejected (static)</th>
                <th class="px-4 py-2 font-medium">Rejected (adaptive)</th>
                <th class="px-4 py-2 font-medium">Restricted at least once</th>
                <th class="px-4 py-2 font-medium">Restricted minutes</th>
              </tr>
            </thead>
            <tbody>
              @for (row of legitimate(section); track row.name) {
                <tr class="border-b border-slate-100">
                  <td class="px-4 py-2">{{ row.name }}</td>
                  <td class="px-4 py-2">{{ row.legitRequests }}</td>
                  <td class="px-4 py-2">{{ row.staticRejected | percent: '1.1-1' }}</td>
                  <td class="px-4 py-2">{{ row.adaptiveRejected | percent: '1.1-1' }}</td>
                  <td class="px-4 py-2">{{ row.clientsRestricted }} of {{ row.clients }}</td>
                  <td class="px-4 py-2">{{ row.restrictedMinutes }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>

        <h3 class="mt-4 text-sm font-medium text-slate-700">What restricted legitimate clients</h3>
        <div class="mt-2 overflow-x-auto rounded-lg bg-white shadow">
          <table class="w-full text-left text-sm">
            <thead class="border-b border-slate-200 text-slate-600">
              <tr>
                <th class="px-4 py-2 font-medium">Dominant feature</th>
                <th class="px-4 py-2 font-medium">Restricted by mistake (minutes)</th>
                <th class="px-4 py-2 font-medium">Recovery (minutes)</th>
              </tr>
            </thead>
            <tbody>
              @for (row of triggers(section); track row.feature) {
                <tr class="border-b border-slate-100">
                  <td class="px-4 py-2">{{ row.feature }}</td>
                  <td class="px-4 py-2">{{ row.mistakes }}</td>
                  <td class="px-4 py-2">{{ row.recovery }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    }

    @if (note(); as text) {
      <h2 class="mt-8 text-base font-semibold text-slate-900">Tuning history</h2>
      <p class="mt-1 text-sm text-slate-600">{{ text }}</p>
      <div class="mt-2 overflow-x-auto rounded-lg bg-white shadow">
        <table class="w-full text-left text-sm">
          <thead class="border-b border-slate-200 text-slate-600">
            <tr>
              <th class="px-4 py-2 font-medium">Step</th>
              <th class="px-4 py-2 font-medium">Change</th>
              <th class="px-4 py-2 font-medium">Seed</th>
              <th class="px-4 py-2 font-medium">Attack served (static)</th>
              <th class="px-4 py-2 font-medium">Attack served (adaptive)</th>
              <th class="px-4 py-2 font-medium">Legitimate rejected</th>
              <th class="px-4 py-2 font-medium">Mistaken minutes</th>
              <th class="px-4 py-2 font-medium">Recovery minutes</th>
            </tr>
          </thead>
          <tbody>
            @for (row of rows(); track row.iteration + row.title) {
              <tr class="border-b border-slate-100">
                <td class="px-4 py-2">{{ row.iteration }}</td>
                <td class="px-4 py-2">{{ row.change }}</td>
                <td class="px-4 py-2">{{ row.title }}</td>
                <td class="px-4 py-2">{{ row.staticAttackServed | percent: '1.1-1' }}</td>
                <td class="px-4 py-2">{{ row.adaptiveAttackServed | percent: '1.1-1' }}</td>
                <td class="px-4 py-2">{{ row.adaptiveLegitRejected | percent: '1.1-1' }}</td>
                <td class="px-4 py-2">{{ row.falsePositiveMinutes }} of {{ row.legitMinutes }}</td>
                <td class="px-4 py-2">{{ row.recoveryMinutes }}</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    }
  `,
})
export class Evaluation implements OnInit {
  private readonly api = inject(EvaluationApi);

  protected readonly results = signal<EvaluationResults | null>(null);
  protected readonly note = signal<string | null>(null);
  protected readonly rows = signal<HistoryRow[]>([]);
  protected readonly error = signal<string | null>(null);

  async ngOnInit(): Promise<void> {
    try {
      const [results, history] = await Promise.all([this.api.results(), this.api.history()]);
      this.results.set(results);
      this.rows.set(this.historyRows(history, results));
      this.note.set(history.note);
    } catch {
      this.error.set('The evaluation data could not be loaded.');
    }
  }

  protected attackers(section: EvaluationSection): EvaluationProfile[] {
    return section.profiles.filter((profile) => profile.attacker);
  }

  protected legitimate(section: EvaluationSection): EvaluationProfile[] {
    return section.profiles.filter((profile) => !profile.attacker);
  }

  protected delay(value: number | null): string {
    return value === null ? 'never' : `${value.toFixed(1)} min`;
  }

  protected triggers(section: EvaluationSection): TriggerRow[] {
    const features = new Set([
      ...Object.keys(section.mistakeTriggers),
      ...Object.keys(section.recoveryTriggers),
    ]);
    return [...features].sort().map((feature) => ({
      feature,
      mistakes: section.mistakeTriggers[feature] ?? 0,
      recovery: section.recoveryTriggers[feature] ?? 0,
    }));
  }

  private historyRows(history: EvaluationHistory, results: EvaluationResults): HistoryRow[] {
    const rows: HistoryRow[] = [];
    for (const iteration of history.iterations) {
      for (const seed of iteration.seeds) {
        rows.push({ iteration: iteration.id, change: iteration.change, ...seed });
      }
    }
    const last = Math.max(0, ...history.iterations.map((iteration) => iteration.id)) + 1;
    for (const section of results.sections) {
      rows.push({
        iteration: last,
        change: history.finalChange,
        title: section.title,
        staticAttackServed: section.headline.staticAttackServed,
        adaptiveAttackServed: section.headline.adaptiveAttackServed,
        adaptiveLegitRejected: section.headline.adaptiveLegitRejected,
        falsePositiveMinutes: section.headline.falsePositiveMinutes,
        legitMinutes: section.headline.legitMinutes,
        recoveryMinutes: section.headline.recoveryMinutes,
      });
    }
    return rows;
  }
}
