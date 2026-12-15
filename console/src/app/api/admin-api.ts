import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ClientPage, ClientResponse, IssuedKey, KeySummary, PlanResponse } from './models';

@Injectable({ providedIn: 'root' })
export class AdminApi {
  private readonly http = inject(HttpClient);

  listClients(search: string, page: number, size: number): Promise<ClientPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    const term = search.trim();
    if (term) {
      params = params.set('query', term);
    }
    return firstValueFrom(this.http.get<ClientPage>('/admin/clients', { params }));
  }

  plans(): Promise<PlanResponse[]> {
    return firstValueFrom(this.http.get<PlanResponse[]>('/admin/plans'));
  }

  createClient(name: string, plan: string): Promise<ClientResponse> {
    return firstValueFrom(this.http.post<ClientResponse>('/admin/clients', { name, plan }));
  }

  suspend(clientId: string): Promise<unknown> {
    return firstValueFrom(this.http.post(`/admin/clients/${clientId}/suspend`, null));
  }

  activate(clientId: string): Promise<unknown> {
    return firstValueFrom(this.http.post(`/admin/clients/${clientId}/activate`, null));
  }

  keys(clientId: string): Promise<KeySummary[]> {
    return firstValueFrom(this.http.get<KeySummary[]>(`/admin/clients/${clientId}/keys`));
  }

  issueKey(clientId: string): Promise<IssuedKey> {
    return firstValueFrom(this.http.post<IssuedKey>(`/admin/clients/${clientId}/keys`, null));
  }

  revokeKey(clientId: string, keyId: string): Promise<unknown> {
    return firstValueFrom(this.http.delete(`/admin/clients/${clientId}/keys/${keyId}`));
  }
}
