import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { authInterceptor } from './auth.interceptor';
import { TokenStore } from './token-store';

describe('authInterceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;
  let store: TokenStore;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'sign-in', children: [] }]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
    store = TestBed.inject(TokenStore);
  });

  afterEach(() => controller.verify());

  it('adds the bearer header to admin requests', () => {
    store.set('secret');
    http.get('/admin/plans').subscribe();
    const request = controller.expectOne('/admin/plans');
    expect(request.request.headers.get('Authorization')).toBe('Bearer secret');
    request.flush([]);
  });

  it('does not add the header to other requests', () => {
    store.set('secret');
    http.get('/assets/data.json').subscribe();
    const request = controller.expectOne('/assets/data.json');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush({});
  });

  it('sends no header without a token', () => {
    http.get('/admin/plans').subscribe();
    const request = controller.expectOne('/admin/plans');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush([]);
  });

  it('clears the token on 401', () => {
    store.set('secret');
    http.get('/admin/plans').subscribe({ error: () => undefined });
    controller
      .expectOne('/admin/plans')
      .flush({ error: 'unauthorized' }, { status: 401, statusText: 'Unauthorized' });
    expect(store.token()).toBeNull();
  });

  it('keeps the token on other errors', () => {
    store.set('secret');
    http.get('/admin/plans').subscribe({ error: () => undefined });
    controller.expectOne('/admin/plans').flush({}, { status: 500, statusText: 'Server Error' });
    expect(store.token()).toBe('secret');
  });
});
