import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  {
    path: 'sign-in',
    loadComponent: () => import('./pages/sign-in/sign-in').then((m) => m.SignIn),
  },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./layout/shell').then((m) => m.Shell),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'overview' },
      {
        path: 'overview',
        data: { title: 'Overview' },
        loadComponent: () => import('./pages/placeholder/placeholder').then((m) => m.Placeholder),
      },
      {
        path: 'clients',
        data: { title: 'Clients' },
        loadComponent: () => import('./pages/placeholder/placeholder').then((m) => m.Placeholder),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
