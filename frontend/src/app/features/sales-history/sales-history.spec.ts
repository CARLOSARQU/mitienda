import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { SaleHistoryEntry } from '../../core/sales/sales.service';
import { ShopContextService } from '../../core/shop/shop-context.service';
import {
  SalesHistory,
  formatLocalDate,
  formatSaleQuantity,
  formatSaleTime,
  localDayRange,
} from './sales-history';

const salesForDay: SaleHistoryEntry[] = [
  {
    id: 5,
    total: 10,
    paymentType: 'CASH',
    paymentMethod: 'CASH',
    cashSessionId: 3,
    customerId: null,
    customerName: null,
    soldByFullName: 'Rosa Diaz',
    note: 'Venta mostrador',
    createdAt: new Date(2026, 11, 26, 16, 45, 0).toISOString(),
    items: [
      { productId: 1, productName: 'Coca Cola', unitPrice: 3.5, quantity: 2, subtotal: 7 },
      { productId: 2, productName: 'Pan', unitPrice: 3, quantity: 1, subtotal: 3 },
    ],
  },
  {
    id: 4,
    total: 15,
    paymentType: 'CASH',
    paymentMethod: 'YAPE',
    cashSessionId: 3,
    customerId: null,
    customerName: null,
    soldByFullName: 'Rosa Diaz',
    note: null,
    createdAt: new Date(2026, 11, 26, 15, 30, 0).toISOString(),
    items: [{ productId: 3, productName: 'Leche', unitPrice: 5, quantity: 3, subtotal: 15 }],
  },
  {
    id: 3,
    total: 25.5,
    paymentType: 'CREDIT',
    paymentMethod: null,
    cashSessionId: null,
    customerId: 7,
    customerName: 'Ana Perez',
    soldByFullName: 'Luis Gomez',
    note: null,
    createdAt: new Date(2026, 11, 26, 12, 10, 0).toISOString(),
    items: [{ productId: 4, productName: 'Arroz', unitPrice: 51, quantity: 0.5, subtotal: 25.5 }],
  },
  {
    id: 2,
    total: 4,
    paymentType: 'CASH',
    paymentMethod: 'PLIN',
    cashSessionId: 3,
    customerId: null,
    customerName: null,
    soldByFullName: 'Luis Gomez',
    note: null,
    createdAt: new Date(2026, 11, 26, 10, 0, 0).toISOString(),
    items: [{ productId: 5, productName: 'Gaseosa', unitPrice: 4, quantity: 1, subtotal: 4 }],
  },
  {
    id: 1,
    total: 6,
    paymentType: 'CASH',
    paymentMethod: 'OTHER',
    cashSessionId: 3,
    customerId: null,
    customerName: null,
    soldByFullName: 'Rosa Diaz',
    note: null,
    createdAt: new Date(2026, 11, 26, 9, 0, 0).toISOString(),
    items: [{ productId: 6, productName: 'Galletas', unitPrice: 6, quantity: 1, subtotal: 6 }],
  },
];

describe('SalesHistory', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<SalesHistory>;

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [SalesHistory],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  function element(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  function text(): string {
    return element().textContent ?? '';
  }

  function createComponent(shopId: number | null = 1): void {
    if (shopId !== null) {
      TestBed.inject(ShopContextService).select(shopId);
    }
    fixture = TestBed.createComponent(SalesHistory);
    fixture.detectChanges();
  }

  function expectSalesRequest(dateValue = formatLocalDate(new Date()), shopId = 1) {
    const range = localDayRange(dateValue);
    const request = httpMock.expectOne(
      (candidate) => candidate.url === `${environment.apiUrl}/api/v1/shops/${shopId}/sales`,
    );
    expect(request.request.method).toBe('GET');
    return { request, range };
  }

  function flushSales(
    list: SaleHistoryEntry[] = salesForDay,
    dateValue = formatLocalDate(new Date()),
    shopId = 1,
  ): void {
    const { request, range } = expectSalesRequest(dateValue, shopId);
    expect(request.request.params.get('from')).toBe(range.from);
    expect(request.request.params.get('to')).toBe(range.to);
    request.flush(list);
    fixture.detectChanges();
  }

  function buttonByText(label: string): HTMLButtonElement | undefined {
    return Array.from(element().querySelectorAll<HTMLButtonElement>('button')).find(
      (button) => button.textContent?.trim() === label,
    );
  }

  function summaryValues(): Record<string, string> {
    return Object.fromEntries(
      Array.from(element().querySelectorAll<HTMLElement>('.stat-card')).map((card) => [
        card.querySelector('.stat-label')?.textContent?.trim() ?? '',
        card.querySelector('.stat-value')?.textContent?.trim() ?? '',
      ]),
    );
  }

  it('shows a prompt when no shop is selected', () => {
    createComponent(null);

    expect(text()).toContain('Elegí una tienda para empezar.');
    expect(element().querySelector('#sales-date')).toBeNull();
  });

  it('loads today sales with local-day boundaries and renders summary and cards', () => {
    createComponent();

    const today = formatLocalDate(new Date());
    const dateInput = element().querySelector<HTMLInputElement>('#sales-date')!;
    expect(dateInput.value).toBe(today);
    expect(text()).toContain('Cargando ventas...');

    const { request, range } = expectSalesRequest(today);
    const now = new Date();
    expect(new Date(range.from).getTime()).toBe(
      new Date(now.getFullYear(), now.getMonth(), now.getDate(), 0, 0, 0).getTime(),
    );
    expect(new Date(range.to).getTime()).toBe(
      new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1, 0, 0, 0).getTime(),
    );
    expect(request.request.params.get('from')).toBe(range.from);
    expect(request.request.params.get('to')).toBe(range.to);
    request.flush(salesForDay);
    fixture.detectChanges();

    expect(element().querySelectorAll('.sale-card')).toHaveLength(5);

    const chips = Array.from(element().querySelectorAll<HTMLElement>('.payment-chip')).map((chip) =>
      chip.textContent?.trim(),
    );
    expect(chips).toEqual(['Efectivo', 'Yape', 'Fiado', 'Plin', 'Otro']);

    expect(text()).toContain('Ventas del día');
    expect(text()).toContain('Total vendido');
    expect(text()).toContain('S/ 60.50');
    expect(text()).toContain('Cliente: Ana Perez');
    expect(text()).toContain('Atendió: Rosa Diaz');
    expect(text()).toContain('Atendió: Luis Gomez');
    expect(text()).toContain('Venta mostrador');
    expect(text()).toContain('16:45');
    expect(text()).toContain('15:30');
    expect(text()).toContain('12:10');
    expect(text()).toContain('10:00');
    expect(text()).toContain('09:00');
    expect(text()).toContain('S/ 10.00');
    expect(text()).toContain('S/ 15.00');
    expect(text()).toContain('S/ 25.50');
    expect(text()).toContain('S/ 4.00');
    expect(text()).toContain('S/ 6.00');

    const details = Array.from(element().querySelectorAll<HTMLDetailsElement>('.sale-details'));
    expect(details).toHaveLength(5);
    expect(details.every((detail) => !detail.open)).toBe(true);
    expect(details[0].querySelector('summary')?.textContent?.trim()).toBe('Ver detalle (2 ítems)');
    expect(details[2].querySelector('summary')?.textContent?.trim()).toBe('Ver detalle (1 ítem)');
  });

  it('reloads with the new local day range when the date changes', () => {
    createComponent();
    flushSales([]);
    expect(text()).toContain('No hay ventas para este día.');

    const dateInput = element().querySelector<HTMLInputElement>('#sales-date')!;
    dateInput.value = '2026-12-25';
    dateInput.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(fixture.componentInstance.selectedDate()).toBe('2026-12-25');
    expect(text()).toContain('Cargando ventas...');

    const { request, range } = expectSalesRequest('2026-12-25');
    expect(new Date(range.from).getTime()).toBe(new Date(2026, 11, 25, 0, 0, 0).getTime());
    expect(new Date(range.to).getTime()).toBe(new Date(2026, 11, 26, 0, 0, 0).getTime());
    expect(request.request.params.get('from')).toBe(range.from);
    expect(request.request.params.get('to')).toBe(range.to);
    request.flush(salesForDay);
    fixture.detectChanges();

    expect(text()).toContain('S/ 60.50');
  });

  it('reloads when the selected shop changes', () => {
    createComponent(1);
    flushSales();
    expect(element().querySelectorAll('.sale-card')).toHaveLength(5);

    TestBed.inject(ShopContextService).select(2);
    fixture.detectChanges();

    const { request, range } = expectSalesRequest(formatLocalDate(new Date()), 2);
    expect(request.request.params.get('from')).toBe(range.from);
    expect(request.request.params.get('to')).toBe(range.to);
    request.flush([salesForDay[0]]);
    fixture.detectChanges();

    expect(element().querySelectorAll('.sale-card')).toHaveLength(1);
    expect(text()).toContain('S/ 10.00');
  });

  it('expands a sale detail and renders its items with trimmed quantities', () => {
    createComponent();
    flushSales();

    const details = Array.from(element().querySelectorAll<HTMLDetailsElement>('.sale-details'));
    const cashDetails = details[0];
    expect(cashDetails.open).toBe(false);

    cashDetails.open = true;
    cashDetails.dispatchEvent(new Event('toggle'));
    fixture.detectChanges();

    expect(cashDetails.open).toBe(true);
    expect(cashDetails.textContent).toContain('2 × Coca Cola');
    expect(cashDetails.textContent).toContain('1 × Pan');
    expect(cashDetails.textContent).toContain('S/ 7.00');
    expect(cashDetails.textContent).toContain('S/ 3.00');

    const creditDetails = details[2];
    expect(creditDetails.textContent).toContain('0.5 × Arroz');
    expect(creditDetails.textContent).toContain('S/ 25.50');
  });

  it('shows the empty state when the day has no sales', () => {
    createComponent();
    expect(text()).toContain('Cargando ventas...');

    flushSales([]);

    expect(text()).toContain('No hay ventas para este día.');
    expect(element().querySelectorAll('.sale-card')).toHaveLength(0);
    expect(element().querySelector('.summary-grid')).toBeNull();
  });

  it('shows the API error detail and reloads on retry', () => {
    createComponent();
    const { request } = expectSalesRequest();
    request.flush(
      { detail: 'El rango de fechas es inválido' },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();

    expect(fixture.componentInstance.error()).toBe('El rango de fechas es inválido');
    expect(text()).toContain('El rango de fechas es inválido');

    const reloadButton = buttonByText('Reintentar');
    expect(reloadButton).toBeTruthy();
    reloadButton!.click();
    fixture.detectChanges();

    expect(text()).toContain('Cargando ventas...');
    flushSales();

    expect(text()).toContain('S/ 60.50');
    expect(fixture.componentInstance.error()).toBeNull();
  });

  it('computes the day summary count, total and payment breakdown', () => {
    createComponent();
    flushSales();

    const summary = fixture.componentInstance.summary();
    expect(summary.count).toBe(5);
    expect(summary.total).toBe(60.5);
    expect(summary.breakdown).toEqual([
      { key: 'efectivo', label: 'Efectivo', amount: 10 },
      { key: 'yape', label: 'Yape', amount: 15 },
      { key: 'plin', label: 'Plin', amount: 4 },
      { key: 'otro', label: 'Otro', amount: 6 },
      { key: 'fiado', label: 'Fiado', amount: 25.5 },
    ]);

    expect(summaryValues()).toEqual({
      'Ventas del día': '5',
      'Total vendido': 'S/ 60.50',
      Efectivo: 'S/ 10.00',
      Yape: 'S/ 15.00',
      Plin: 'S/ 4.00',
      Otro: 'S/ 6.00',
      Fiado: 'S/ 25.50',
    });
  });

  it('shows only non-zero payment categories in the summary', () => {
    createComponent();
    flushSales([salesForDay[1]]);

    expect(Object.keys(summaryValues())).toEqual(['Ventas del día', 'Total vendido', 'Yape']);
    expect(text()).not.toContain('Efectivo');
    expect(text()).not.toContain('Plin');
    expect(text()).not.toContain('Otro');
    expect(text()).not.toContain('Fiado');
  });

  describe('helpers', () => {
    it('formats local dates without UTC shift', () => {
      expect(formatLocalDate(new Date(2026, 11, 26, 23, 59, 59, 999))).toBe('2026-12-26');
      expect(formatLocalDate(new Date(2026, 0, 5, 0, 0, 0))).toBe('2026-01-05');
      expect(formatLocalDate(new Date(2026, 0, 1, 0, 30, 0))).toBe('2026-01-01');
    });

    it('builds the local day range covering 23:59 boundaries', () => {
      const { from, to } = localDayRange('2026-12-26');
      const start = new Date(2026, 11, 26, 0, 0, 0);
      const end = new Date(2026, 11, 27, 0, 0, 0);

      expect(from).toBe(start.toISOString());
      expect(to).toBe(end.toISOString());

      const lastInstant = new Date(2026, 11, 26, 23, 59, 59, 999);
      expect(lastInstant.getTime()).toBeGreaterThanOrEqual(start.getTime());
      expect(lastInstant.getTime()).toBeLessThan(end.getTime());
      expect(new Date(to).getHours()).toBe(0);
      expect(new Date(to).getDate()).toBe(27);
    });

    it('rolls the local day range over month and year boundaries', () => {
      expect(localDayRange('2026-12-31').to).toBe(new Date(2027, 0, 1, 0, 0, 0).toISOString());
      expect(localDayRange('2028-02-29').to).toBe(new Date(2028, 2, 1, 0, 0, 0).toISOString());
    });

    it('formats quantities and sale times', () => {
      expect(formatSaleQuantity(2)).toBe('2');
      expect(formatSaleQuantity(0.5)).toBe('0.5');
      expect(formatSaleQuantity(2.5)).toBe('2.5');
      expect(formatSaleTime(new Date(2026, 11, 26, 16, 45, 0).toISOString())).toBe('16:45');
      expect(formatSaleTime('not-a-date')).toBe('—');
    });
  });
});
