import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

@Component({
  selector: 'app-placeholder',
  template: `
    <h1 class="text-lg font-semibold text-slate-900">{{ title }}</h1>
    <p class="mt-2 text-sm text-slate-600">This screen is added in a later phase.</p>
  `,
})
export class Placeholder {
  protected readonly title = inject(ActivatedRoute).snapshot.data['title'] as string;
}
