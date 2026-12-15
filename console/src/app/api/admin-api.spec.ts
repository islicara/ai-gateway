import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AdminApi } from './admin-api';

describe('AdminApi', () => {
  let api: AdminApi;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    api = TestBed.inject(AdminApi);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  it('sends page, size and the trimmed search term', async () => {
    const result = api.listClients('  acme ', 2, 25);
    const request = controller.expectOne((r) => r.url === '/admin/clients');
    expect(request.request.params.get('page')).toBe('2');
    expect(request.request.params.get('size')).toBe('25');
    expect(request.request.params.get('query')).toBe('acme');
    request.flush({ items: [], page: 2, size: 25, totalElements: 0, totalPages: 0 });
    expect((await result).items).toEqual([]);
  });

  it('omits the search parameter when the term is blank', async () => {
    const result = api.listClients('   ', 0, 20);
    const request = controller.expectOne((r) => r.url === '/admin/clients');
    expect(request.request.params.has('query')).toBe(false);
    request.flush({ items: [], page: 0, size: 20, totalElements: 0, totalPages: 0 });
    await result;
  });

  it('creates a client with name and plan', async () => {
    const result = api.createClient('Acme', 'free');
    const request = controller.expectOne('/admin/clients');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ name: 'Acme', plan: 'free' });
    request.flush({ id: '1', name: 'Acme', plan: 'free', status: 'ACTIVE' });
    expect((await result).name).toBe('Acme');
  });

  it('revokes a key with DELETE', async () => {
    const result = api.revokeKey('c1', 'k1');
    const request = controller.expectOne('/admin/clients/c1/keys/k1');
    expect(request.request.method).toBe('DELETE');
    request.flush(null);
    await result;
  });
});
