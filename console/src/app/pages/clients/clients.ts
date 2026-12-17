import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../../api/admin-api';
import { ClientPage, IssuedKey, KeySummary, PlanResponse } from '../../api/models';

const PAGE_SIZE = 20;

@Component({
  selector: 'app-clients',
  imports: [RouterLink],
  template: `
    <div class="flex items-center justify-between">
      <h1 class="text-lg font-semibold text-slate-900">Clients</h1>
      <form class="flex gap-2" (submit)="applySearch($event, term.value)">
        <input
          #term
          type="search"
          placeholder="Search by name"
          aria-label="Search by name"
          class="rounded border border-slate-300 px-3 py-1.5 text-sm"
        />
        <button class="rounded border border-slate-300 px-3 py-1.5 text-sm hover:bg-slate-100">
          Search
        </button>
      </form>
    </div>

    <form
      class="mt-4 flex flex-wrap items-end gap-3 rounded-lg bg-white p-4 shadow"
      (submit)="create($event, newName.value, newPlan.value)"
    >
      <div>
        <label for="new-name" class="block text-sm font-medium text-slate-700">New client</label>
        <input
          #newName
          id="new-name"
          maxlength="120"
          placeholder="Name"
          class="mt-1 rounded border border-slate-300 px-3 py-1.5 text-sm"
        />
      </div>
      <div>
        <label for="new-plan" class="block text-sm font-medium text-slate-700">Plan</label>
        <select
          #newPlan
          id="new-plan"
          class="mt-1 rounded border border-slate-300 px-3 py-1.5 text-sm"
        >
          @for (plan of plans(); track plan.name) {
            <option [value]="plan.name">
              {{ plan.name }} ({{ plan.requestsPerMinute }}/min, burst {{ plan.burst }})
            </option>
          }
        </select>
      </div>
      <button
        class="rounded bg-slate-900 px-4 py-1.5 text-sm font-medium text-white hover:bg-slate-800"
      >
        Create
      </button>
    </form>

    @if (error(); as message) {
      <p role="alert" class="mt-4 text-sm text-red-700">{{ message }}</p>
    }

    @if (issued(); as shown) {
      <section class="mt-4 rounded-lg border border-amber-300 bg-amber-50 p-4" role="status">
        <p class="text-sm font-medium text-slate-900">
          New key for {{ shown.client }}. It is shown only once.
        </p>
        <code class="mt-2 block break-all rounded bg-white p-2 text-sm">{{ shown.key.apiKey }}</code>
        <div class="mt-3 flex gap-3 text-sm">
          <button type="button" class="font-medium text-slate-900 underline" (click)="copy(shown.key.apiKey)">
            {{ copied() ? 'Copied' : 'Copy' }}
          </button>
          <button type="button" class="text-slate-600 underline" (click)="dismissKey()">Done</button>
        </div>
      </section>
    }

    <div class="mt-4 overflow-x-auto rounded-lg bg-white shadow">
      <table class="w-full text-left text-sm">
        <thead class="border-b border-slate-200 text-slate-600">
          <tr>
            <th class="px-4 py-2 font-medium">Name</th>
            <th class="px-4 py-2 font-medium">Plan</th>
            <th class="px-4 py-2 font-medium">Status</th>
            <th class="px-4 py-2 font-medium">Created</th>
            <th class="px-4 py-2"></th>
          </tr>
        </thead>
        <tbody>
          @for (client of page()?.items ?? []; track client.id) {
            <tr class="border-b border-slate-100">
              <td class="px-4 py-2 text-slate-900"><a [routerLink]="['/clients', client.id]" class="underline">{{ client.name }}</a></td>
              <td class="px-4 py-2">{{ client.plan }}</td>
              <td class="px-4 py-2">{{ client.status }}</td>
              <td class="px-4 py-2">{{ client.createdAt }}</td>
              <td class="px-4 py-2 text-right whitespace-nowrap">
                <button type="button" class="mr-3 underline" (click)="toggleKeys(client.id)">
                  {{ expanded() === client.id ? 'Hide keys' : 'Keys' }}
                </button>
                <button type="button" class="mr-3 underline" (click)="issueKey(client.id, client.name)">
                  New key
                </button>
                <button type="button" class="underline" (click)="toggleStatus(client.id, client.status)">
                  {{ isSuspended(client.status) ? 'Activate' : 'Suspend' }}
                </button>
              </td>
            </tr>
            @if (expanded() === client.id) {
              <tr class="border-b border-slate-100 bg-slate-50">
                <td colspan="5" class="px-4 py-3">
                  @if (keys().length === 0) {
                    <p class="text-slate-600">No keys.</p>
                  }
                  @for (key of keys(); track key.id) {
                    <div class="flex items-center justify-between py-1">
                      <span>
                        <code>{{ key.prefix }}…</code>
                        <span class="ml-3 text-slate-600">created {{ key.createdAt }}</span>
                        @if (key.revokedAt) {
                          <span class="ml-3 text-red-700">revoked {{ key.revokedAt }}</span>
                        }
                      </span>
                      @if (!key.revokedAt) {
                        <button type="button" class="underline" (click)="revoke(client.id, key.id)">
                          Revoke
                        </button>
                      }
                    </div>
                  }
                </td>
              </tr>
            }
          } @empty {
            <tr>
              <td colspan="5" class="px-4 py-6 text-center text-slate-600">
                {{ loading() ? 'Loading' : 'No clients.' }}
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>

    @if (page(); as current) {
      <div class="mt-3 flex items-center justify-between text-sm text-slate-600">
        <span>{{ current.totalElements }} clients, page {{ current.page + 1 }} of {{ pageCount(current) }}</span>
        <span class="flex gap-3">
          <button type="button" class="underline disabled:opacity-40" [disabled]="current.page === 0" (click)="goTo(current.page - 1)">
            Previous
          </button>
          <button type="button" class="underline disabled:opacity-40" [disabled]="current.page + 1 >= current.totalPages" (click)="goTo(current.page + 1)">
            Next
          </button>
        </span>
      </div>
    }
  `,
})
export class Clients implements OnInit {
  private readonly api = inject(AdminApi);

  protected readonly page = signal<ClientPage | null>(null);
  protected readonly plans = signal<PlanResponse[]>([]);
  protected readonly keys = signal<KeySummary[]>([]);
  protected readonly expanded = signal<string | null>(null);
  protected readonly issued = signal<{ client: string; key: IssuedKey } | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly loading = signal(false);
  protected readonly copied = signal(false);

  private search = '';
  private pageIndex = 0;

  async ngOnInit(): Promise<void> {
    await this.run(async () => {
      this.plans.set(await this.api.plans());
      await this.load();
    });
  }

  protected pageCount(current: ClientPage): number {
    return Math.max(current.totalPages, 1);
  }

  protected isSuspended(status: string): boolean {
    return status.toUpperCase() === 'SUSPENDED';
  }

  protected async applySearch(event: Event, term: string): Promise<void> {
    event.preventDefault();
    this.search = term;
    this.pageIndex = 0;
    await this.run(() => this.load());
  }

  protected async goTo(index: number): Promise<void> {
    this.pageIndex = Math.max(index, 0);
    await this.run(() => this.load());
  }

  protected async create(event: Event, name: string, plan: string): Promise<void> {
    event.preventDefault();
    if (!name.trim() || !plan) {
      this.error.set('Enter a name and choose a plan.');
      return;
    }
    await this.run(async () => {
      await this.api.createClient(name.trim(), plan);
      this.pageIndex = 0;
      await this.load();
    });
  }

  protected async issueKey(clientId: string, clientName: string): Promise<void> {
    await this.run(async () => {
      const key = await this.api.issueKey(clientId);
      this.copied.set(false);
      this.issued.set({ client: clientName, key });
      if (this.expanded() === clientId) {
        this.keys.set(await this.api.keys(clientId));
      }
    });
  }

  protected async toggleKeys(clientId: string): Promise<void> {
    if (this.expanded() === clientId) {
      this.expanded.set(null);
      return;
    }
    await this.run(async () => {
      this.keys.set(await this.api.keys(clientId));
      this.expanded.set(clientId);
    });
  }

  protected async revoke(clientId: string, keyId: string): Promise<void> {
    await this.run(async () => {
      await this.api.revokeKey(clientId, keyId);
      this.keys.set(await this.api.keys(clientId));
    });
  }

  protected async toggleStatus(clientId: string, status: string): Promise<void> {
    await this.run(async () => {
      if (this.isSuspended(status)) {
        await this.api.activate(clientId);
      } else {
        await this.api.suspend(clientId);
      }
      await this.load();
    });
  }

  protected async copy(value: string): Promise<void> {
    await navigator.clipboard.writeText(value);
    this.copied.set(true);
  }

  protected dismissKey(): void {
    this.issued.set(null);
  }

  private async load(): Promise<void> {
    this.page.set(await this.api.listClients(this.search, this.pageIndex, PAGE_SIZE));
  }

  private async run(action: () => Promise<void>): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      await action();
    } catch (error) {
      this.error.set(this.describe(error));
    } finally {
      this.loading.set(false);
    }
  }

  private describe(error: unknown): string {
    if (error instanceof HttpErrorResponse) {
      const message = (error.error as { message?: string } | null)?.message;
      if (message) {
        return message;
      }
      if (error.status === 0) {
        return 'The control plane is not reachable.';
      }
      return `Request failed (${error.status}).`;
    }
    return 'Request failed.';
  }
}
