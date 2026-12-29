import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { EvaluationHistory, EvaluationResults } from './evaluation-models';

@Injectable({ providedIn: 'root' })
export class EvaluationApi {
  private readonly http = inject(HttpClient);

  results(): Promise<EvaluationResults> {
    return firstValueFrom(this.http.get<EvaluationResults>('/evaluation/results.json'));
  }

  history(): Promise<EvaluationHistory> {
    return firstValueFrom(this.http.get<EvaluationHistory>('/evaluation/history.json'));
  }
}
