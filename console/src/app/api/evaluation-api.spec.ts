import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { EvaluationApi } from './evaluation-api';

describe('EvaluationApi', () => {
  let api: EvaluationApi;
  let controller: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    api = TestBed.inject(EvaluationApi);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  it('loads the generated results without an authorization header', async () => {
    const result = api.results();
    const request = controller.expectOne('/evaluation/results.json');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush({ scenario: 's', sections: [] });
    expect((await result).sections).toEqual([]);
  });

  it('loads the history snapshot', async () => {
    const result = api.history();
    controller.expectOne('/evaluation/history.json').flush({ note: 'n', finalChange: 'f', iterations: [] });
    expect((await result).iterations).toEqual([]);
  });
});
