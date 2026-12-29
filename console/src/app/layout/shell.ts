import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Session } from '../core/auth/session';

@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <div class="min-h-screen bg-slate-50">
      <header class="border-b border-slate-200 bg-white">
        <div class="mx-auto flex max-w-6xl items-center justify-between px-4 py-3">
          <div class="flex items-center gap-6">
            <span class="font-semibold text-slate-900">AI Gateway Console</span>
            <nav class="flex gap-4 text-sm">
              <a
                routerLink="/overview"
                routerLinkActive="font-medium text-slate-900"
                class="text-slate-600 hover:text-slate-900"
                >Overview</a
              >
              <a
                routerLink="/clients"
                routerLinkActive="font-medium text-slate-900"
                class="text-slate-600 hover:text-slate-900"
                >Clients</a
              >
              <a
                routerLink="/evaluation"
                routerLinkActive="font-medium text-slate-900"
                class="text-slate-600 hover:text-slate-900"
                >Evaluation</a
              >
            </nav>
          </div>
          <button
            type="button"
            (click)="signOut()"
            class="text-sm text-slate-600 hover:text-slate-900"
          >
            Sign out
          </button>
        </div>
      </header>
      <main class="mx-auto max-w-6xl px-4 py-6">
        <router-outlet />
      </main>
    </div>
  `,
})
export class Shell {
  private readonly session = inject(Session);

  protected signOut(): void {
    void this.session.signOut();
  }
}
