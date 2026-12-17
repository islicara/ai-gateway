import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { AdminApi } from '../../api/admin-api';
import { ClientResponse, LimitView, MinuteStats, ScoreEntry } from '../../api/models';
import { ChartSeries, LineChartView } from '../../shared/line-chart';

const MINUTE_MS = 60_000;

@Component({
  selector: 'app-client-detail',
  imports: [RouterLink, LineChartView],
  template: `
    <a routerLink="/clients" class="text-sm text-slate-600 underline">Clients</a>

    @if (error(); as message) {
      <p role="alert" class="mt-4 text-sm text-red-700">{{ message }}</p>
    }

    @if (client(); as current) {
      <h1 class="mt-2 text-lg font-semibold text-slate-900">{{ current.name }}</h1>
      <p class="text-sm text-slate-600">{{ current.plan }} plan, {{ current.status }}</p>
    }

    @if (limit(); as view) {
      <section class="mt-4 rounded-lg bg-white p-4 shadow">
        <h2 class="text-sm font-medium text-slate-700">Current limit</h2>
        <dl class="mt-2 grid grid-cols-2 gap-3 text-sm md:grid-cols-4">
          <div>
            <dt class="text-slate-600">Plan</dt>
            <dd>{{ view.planRequestsPerMinute }}/min, burst {{ view.planBurst }}</dd>
          </div>
          <div>
            <dt class="text-slate-600">Effective</dt>
            <dd>{{ view.effectiveRequestsPerMinute }}/min, burst {{ view.effectiveBurst }}</dd>
          </div>
          <div>
            <dt class="text-slate-600">Factor</dt>
            <dd>{{ view.factor }}</dd>
          </div>
          <div>
            <dt class="text-slate-600">State</dt>
            <dd [class]="view.restricted ? 'font-medium text-red-700' : ''">
              {{ view.restricted ? 'Restricted' : 'Normal' }}
              @if (view.score !== null) {
                (score {{ view.score }})
              } @else {
                (not scored yet)
              }
            </dd>
          </div>
        </dl>
      </section>
    }

    <div class="mt-4 flex items-center gap-2 text-sm">
      <label for="minutes" class="text-slate-700">Window</label>
      <select
        #range
        id="minutes"
        class="rounded border border-slate-300 px-2 py-1"
        (change)="setMinutes(+range.value)"
      >
        @for (option of options; track option) {
          <option [value]="option" [selected]="option === minutes()">{{ option }} minutes</option>
        }
      </select>
    </div>

    <section class="mt-4 rounded-lg bg-white p-4 shadow">
      <h2 class="text-sm font-medium text-slate-700">Requests per minute</h2>
      <app-line-chart label="Requests and rate-limited requests per minute" [series]="trafficSeries()" />
    </section>

    <section class="mt-4 rounded-lg bg-white p-4 shadow">
      <h2 class="text-sm font-medium text-slate-700">Anomaly score</h2>
      @if (warmingUp()) {
        <p class="text-sm text-slate-600">
          Still warming up: scores stay at 0 for the first minutes, so a flat line does not mean healthy.
        </p>
      }
      @if (scores().length === 0) {
        <p class="py-6 text-center text-sm text-slate-600">No scores in this window.</p>
      } @else {
        <app-line-chart label="Anomaly score per minute" [series]="scoreSeries()" [max]="1" />
      }
    </section>
  `,
})
export class ClientDetail implements OnInit {
  private readonly api = inject(AdminApi);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';

  protected readonly options = [15, 30, 60];
  protected readonly minutes = signal(60);
  protected readonly client = signal<ClientResponse | null>(null);
  protected readonly limit = signal<LimitView | null>(null);
  protected readonly stats = signal<MinuteStats[]>([]);
  protected readonly scores = signal<ScoreEntry[]>([]);
  protected readonly error = signal<string | null>(null);

  protected readonly warmingUp = computed(() => this.scores().some((entry) => entry.warmingUp));

  protected readonly trafficSeries = computed<ChartSeries[]>(() => [
    {
      name: 'Requests',
      color: '#0f172a',
      data: this.stats().map((row) => [row.start, row.requests] as [string, number]),
    },
    {
      name: 'Rate limited',
      color: '#b91c1c',
      data: this.stats().map((row) => [row.start, row.rateLimited] as [string, number]),
    },
  ]);

  protected readonly scoreSeries = computed<ChartSeries[]>(() => [
    {
      name: 'Score',
      color: '#b45309',
      data: this.scores().map(
        (entry) => [new Date(entry.minute * MINUTE_MS).toISOString(), entry.score] as [string, number],
      ),
    },
  ]);

  async ngOnInit(): Promise<void> {
    await this.load();
  }

  protected async setMinutes(value: number): Promise<void> {
    this.minutes.set(value);
    await this.load();
  }

  private async load(): Promise<void> {
    this.error.set(null);
    const minutes = this.minutes();
    const results = await Promise.allSettled([
      this.api.client(this.id).then((value) => this.client.set(value)),
      this.api.limit(this.id).then((value) => this.limit.set(value)),
      this.api.stats(this.id, minutes).then((value) => this.stats.set(value)),
      this.api.scoreHistory(this.id, minutes).then((value) => this.scores.set(value)),
    ]);
    const labels = ['client', 'limit', 'traffic', 'score history'];
    const failures = results
      .map((result, index) =>
        result.status === 'rejected' ? `${labels[index]}: ${this.describe(result.reason)}` : null,
      )
      .filter((message): message is string => message !== null);
    if (failures.length > 0) {
      this.error.set(failures.join(' '));
    }
  }
  private describe(error: unknown): string {
    if (error instanceof HttpErrorResponse) {
      if (error.status === 404) {
        return 'Client not found.';
      }
      if (error.status === 0) {
        return 'The control plane is not reachable.';
      }
      return `Request failed (${error.status}).`;
    }
    return 'Request failed.';
  }
}
