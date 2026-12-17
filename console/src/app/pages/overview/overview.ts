import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../../api/admin-api';
import { Overview as OverviewData } from '../../api/models';

@Component({
  selector: 'app-overview',
  imports: [RouterLink],
  template: `
    <h1 class="text-lg font-semibold text-slate-900">Overview</h1>

    @if (error(); as message) {
      <p role="alert" class="mt-4 text-sm text-red-700">{{ message }}</p>
    }

    @if (data(); as overview) {
      <dl class="mt-4 grid grid-cols-2 gap-3 md:grid-cols-5">
        @for (tile of tiles(overview); track tile.label) {
          <div class="rounded-lg bg-white p-4 shadow">
            <dt class="text-sm text-slate-600">{{ tile.label }}</dt>
            <dd class="mt-1 text-2xl font-semibold text-slate-900">{{ tile.value }}</dd>
          </div>
        }
      </dl>

      <h2 class="mt-6 text-sm font-medium text-slate-700">Restricted clients</h2>
      <div class="mt-2 overflow-x-auto rounded-lg bg-white shadow">
        <table class="w-full text-left text-sm">
          <thead class="border-b border-slate-200 text-slate-600">
            <tr>
              <th class="px-4 py-2 font-medium">Client</th>
              <th class="px-4 py-2 font-medium">Score</th>
              <th class="px-4 py-2 font-medium">Factor</th>
              <th class="px-4 py-2 font-medium">Limit</th>
            </tr>
          </thead>
          <tbody>
            @for (row of overview.restrictedClients; track row.clientId) {
              <tr class="border-b border-slate-100">
                <td class="px-4 py-2">
                  <a [routerLink]="['/clients', row.clientId]" class="underline">{{ row.name }}</a>
                </td>
                <td class="px-4 py-2">{{ row.score }}</td>
                <td class="px-4 py-2">{{ row.factor }}</td>
                <td class="px-4 py-2">{{ row.requestsPerMinute }}/min, burst {{ row.burst }}</td>
              </tr>
            } @empty {
              <tr>
                <td colspan="4" class="px-4 py-6 text-center text-slate-600">
                  No restricted clients.
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
      <p class="mt-2 text-xs text-slate-600">Generated at {{ overview.generatedAt }}</p>
    }
  `,
})
export class Overview implements OnInit {
  private readonly api = inject(AdminApi);

  protected readonly data = signal<OverviewData | null>(null);
  protected readonly error = signal<string | null>(null);

  async ngOnInit(): Promise<void> {
    try {
      this.data.set(await this.api.overview());
    } catch (error) {
      this.error.set(
        error instanceof HttpErrorResponse && error.status === 0
          ? 'The control plane is not reachable.'
          : 'Request failed.',
      );
    }
  }

  protected tiles(overview: OverviewData): { label: string; value: number }[] {
    return [
      { label: 'Clients', value: overview.clients },
      { label: 'Active', value: overview.activeClients },
      { label: 'Suspended', value: overview.suspendedClients },
      { label: 'Active keys', value: overview.activeKeys },
      { label: 'Recently active', value: overview.recentlyActiveClients },
    ];
  }
}
