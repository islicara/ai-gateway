import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { TokenStore } from './token-store';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const store = inject(TokenStore);
  const router = inject(Router);
  const token = store.token();

  if (!token || !request.url.startsWith('/admin')) {
    return next(request);
  }

  const authorized = request.clone({ setHeaders: { Authorization: `Bearer ${token}` } });

  return next(authorized).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401) {
        store.clear();
        void router.navigate(['/sign-in']);
      }
      return throwError(() => error);
    }),
  );
};
