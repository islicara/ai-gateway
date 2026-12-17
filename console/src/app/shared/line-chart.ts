import {
  AfterViewInit,
  Component,
  ElementRef,
  OnDestroy,
  effect,
  input,
  viewChild,
} from '@angular/core';
import { LineChart } from 'echarts/charts';
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components';
import * as echarts from 'echarts/core';
import { CanvasRenderer } from 'echarts/renderers';

echarts.use([LineChart, GridComponent, TooltipComponent, LegendComponent, CanvasRenderer]);

export interface ChartSeries {
  name: string;
  data: [string, number][];
  color: string;
}

@Component({
  selector: 'app-line-chart',
  template: `<div #host class="h-64 w-full" role="img" [attr.aria-label]="label()"></div>`,
})
export class LineChartView implements AfterViewInit, OnDestroy {
  readonly label = input.required<string>();
  readonly series = input.required<ChartSeries[]>();
  readonly max = input<number | null>(null);

  private readonly host = viewChild.required<ElementRef<HTMLDivElement>>('host');
  private chart: echarts.ECharts | null = null;
  private readonly onResize = () => this.chart?.resize();

  constructor() {
    effect(() => {
      const series = this.series();
      const max = this.max();
      this.chart?.setOption(this.option(series, max), true);
    });
  }

  ngAfterViewInit(): void {
    this.chart = echarts.init(this.host().nativeElement);
    this.chart.setOption(this.option(this.series(), this.max()), true);
    window.addEventListener('resize', this.onResize);
  }

  ngOnDestroy(): void {
    window.removeEventListener('resize', this.onResize);
    this.chart?.dispose();
    this.chart = null;
  }

  private option(series: ChartSeries[], max: number | null): echarts.EChartsCoreOption {
    return {
      animation: false,
      color: series.map((s) => s.color),
      grid: { left: 40, right: 16, top: 32, bottom: 28 },
      legend: { top: 0 },
      tooltip: { trigger: 'axis' },
      xAxis: { type: 'time' },
      yAxis: { type: 'value', min: 0, max: max ?? undefined },
      series: series.map((s) => ({
        name: s.name,
        type: 'line',
        showSymbol: s.data.length < 60,
        data: s.data,
      })),
    };
  }
}
