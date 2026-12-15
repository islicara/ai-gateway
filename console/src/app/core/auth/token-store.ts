import { Injectable, computed, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class TokenStore {
  private readonly value = signal<string | null>(null);

  readonly token = this.value.asReadonly();
  readonly authenticated = computed(() => this.value() !== null);

  set(token: string): void {
    this.value.set(token);
  }

  clear(): void {
    this.value.set(null);
  }
}
