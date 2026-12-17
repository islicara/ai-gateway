import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AdminApi } from './admin-api';

describe('AdminApi detail calls', () => {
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

  it('requests stats with the minutes parameter', async () => {
    const result = api.stats('c1', 60);
    const request = controller.expectOne((r) => r.url === '/admin/clients/c1/stats');
    expect(request.request.params.get('minutes')).toBe('60');
    request.flush([]);
    expect(await result).toEqual([]);
  });

  it('requests score history with the minutes parameter', async () => {
    const result = api.scoreHistory('c1', 15);
    const request = controller.expectOne((r) => r.url === '/admin/clients/c1/score-history');
    expect(request.request.params.get('minutes')).toBe('15');
    request.flush([]);
    expect(await result).toEqual([]);
  });

  it('keeps null score, minute and action on an unscored limit', async () => {
    const result = api.limit('c1');
    controller.expectOne('/admin/clients/c1/limit').flush({
      clientId: 'c1',
      planRequestsPerMinute: 60,
      planBurst: 20,
      effectiveRequestsPerMinute: 60,
      effectiveBurst: 20,
      factor: 1,
      restricted: false,
      score: null,
      minute: null,
      action: null,
    });
    const view = await result;
    expect(view.score).toBeNull();
    expect(view.restricted).toBe(false);
  });
});
