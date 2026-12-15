import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { TokenStore } from './token-store';

export type SignInResult = 'ok' | 'invalid' | 'unreachable';

@Injectable({ providedIn: 'root' })
export class Session {
  private readonly http = inject(HttpClient);
  private readonly store = inject(TokenStore);
  private readonly router = inject(Router);

  async signIn(token: string): Promise<SignInResult> {
    this.store.set(token);
    try {
      await firstValueFrom(this.http.get('/admin/plans'));
      return 'ok';
    } catch (error) {
      this.store.clear();
      if (error instanceof HttpErrorResponse && error.status === 401) {
        return 'invalid';
      }
      return 'unreachable';
    }
  }

  async signOut(): Promise<void> {
    this.store.clear();
    await this.router.navigate(['/sign-in']);
  }
}
