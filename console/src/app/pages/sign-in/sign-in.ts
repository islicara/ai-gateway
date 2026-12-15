import { Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Session } from '../../core/auth/session';

@Component({
  selector: 'app-sign-in',
  template: `
    <main class="flex min-h-screen items-center justify-center bg-slate-50 p-4">
      <form
        class="w-full max-w-sm rounded-lg bg-white p-6 shadow"
        (submit)="submit($event, token.value)"
      >
        <h1 class="text-xl font-semibold text-slate-900">AI Gateway Console</h1>
        <p class="mt-1 text-sm text-slate-600">Enter the admin token to continue.</p>
        <label for="token" class="mt-6 block text-sm font-medium text-slate-700">Admin token</label>
        <input
          #token
          id="token"
          type="password"
          autocomplete="off"
          class="mt-1 block w-full rounded border border-slate-300 px-3 py-2 text-sm focus:border-slate-500 focus:outline-none"
        />
        @if (error(); as message) {
          <p role="alert" class="mt-3 text-sm text-red-700">{{ message }}</p>
        }
        <button
          type="submit"
          [disabled]="busy()"
          class="mt-6 w-full rounded bg-slate-900 px-4 py-2 text-sm font-medium text-white hover:bg-slate-800 disabled:opacity-50"
        >
          {{ busy() ? 'Checking' : 'Sign in' }}
        </button>
      </form>
    </main>
  `,
})
export class SignIn {
  private readonly session = inject(Session);
  private readonly router = inject(Router);

  protected readonly busy = signal(false);
  protected readonly error = signal<string | null>(null);

  protected async submit(event: Event, value: string): Promise<void> {
    event.preventDefault();
    const token = value.trim();
    if (!token) {
      this.error.set('Enter the admin token.');
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    const result = await this.session.signIn(token);
    this.busy.set(false);
    if (result === 'ok') {
      await this.router.navigate(['/']);
      return;
    }
    this.error.set(
      result === 'invalid' ? 'The token was rejected.' : 'The control plane is not reachable.',
    );
  }
}
