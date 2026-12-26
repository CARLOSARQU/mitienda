import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { CashSession, Sale, SaleHistoryEntry, SaleInput, SalesService } from './sales.service';

describe('SalesService', () => {
  let service: SalesService;
  let httpMock: HttpTestingController;

  const openSession: CashSession = {
    id: 3,
    openingAmount: 100,
    openedAt: '2026-01-01T08:00:00Z',
    expectedAmount: 100,
    countedAmount: null,
    difference: null,
    closedAt: null,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(SalesService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('creates a sale with POST and sends the input body', () => {
    const input: SaleInput = {
      paymentType: 'CASH',
      paymentMethod: 'CASH',
      items: [{ productId: 1, quantity: 2 }],
    };
    const created: Sale = {
      id: 42,
      total: 7,
      paymentType: 'CASH',
      paymentMethod: 'CASH',
      cashSessionId: 3,
      createdAt: '2026-01-01T10:00:00Z',
      items: [{ productId: 1, productName: 'Coca Cola', unitPrice: 3.5, quantity: 2, subtotal: 7 }],
    };

    let received: Sale | undefined;
    service.createSale(1, input).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(input);
    request.flush(created);

    expect(received).toEqual(created);
  });

  it('creates a credit sale without a payment method', () => {
    const input: SaleInput = {
      paymentType: 'CREDIT',
      customerId: 7,
      items: [{ productId: 1, quantity: 1 }],
    };

    service.createSale(1, input).subscribe();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(input);
    request.flush({} as Sale);
  });

  it('lists sales without query params when no range is provided', () => {
    const entries: SaleHistoryEntry[] = [
      {
        id: 7,
        total: 12,
        paymentType: 'CASH',
        paymentMethod: 'YAPE',
        cashSessionId: 3,
        customerId: null,
        customerName: null,
        soldByFullName: 'Carla Torres',
        note: 'Venta mostrador',
        createdAt: '2026-12-26T15:30:00.000Z',
        items: [
          {
            productId: 1,
            productName: 'Coca Cola',
            unitPrice: 3.5,
            quantity: 2,
            subtotal: 7,
          },
        ],
      },
    ];
    const url = `${environment.apiUrl}/api/v1/shops/1/sales`;

    let received: SaleHistoryEntry[] | undefined;
    service.listSales(1).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(url);
    expect(request.request.method).toBe('GET');
    expect(request.request.urlWithParams).toBe(url);
    expect(request.request.params.has('from')).toBe(false);
    expect(request.request.params.has('to')).toBe(false);
    request.flush(entries);

    expect(received).toEqual(entries);
  });

  it('lists sales with both range params encoded as instants', () => {
    const url = `${environment.apiUrl}/api/v1/shops/2/sales`;
    const from = '2026-12-26T05:00:00.000+00:00';
    const to = '2026-12-27T05:00:00.000+00:00';

    service.listSales(2, { from, to }).subscribe();

    const request = httpMock.expectOne((candidate) => candidate.url === url);
    expect(request.request.method).toBe('GET');
    expect(request.request.params.get('from')).toBe(from);
    expect(request.request.params.get('to')).toBe(to);
    expect(request.request.urlWithParams).toContain('from=2026-12-26T05:00:00.000%2B00:00');
    expect(request.request.urlWithParams).toContain('to=2026-12-27T05:00:00.000%2B00:00');
    request.flush([]);
  });

  it('lists sales with only the provided range param', () => {
    const url = `${environment.apiUrl}/api/v1/shops/1/sales`;
    const from = '2026-12-26T05:00:00.000Z';

    service.listSales(1, { from }).subscribe();

    const request = httpMock.expectOne((candidate) => candidate.url === url);
    expect(request.request.method).toBe('GET');
    expect(request.request.params.get('from')).toBe(from);
    expect(request.request.params.has('to')).toBe(false);
    expect(request.request.urlWithParams).not.toContain('to=');
    request.flush([]);
  });

  it('gets the current cash session with GET', () => {
    let received: CashSession | null | undefined;
    service.getCurrentCashSession(1).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/cash-sessions/current`,
    );
    expect(request.request.method).toBe('GET');
    request.flush(openSession);

    expect(received).toEqual(openSession);
  });

  it('maps a 204 current cash session response to null', () => {
    let received: CashSession | null | undefined = openSession;
    service.getCurrentCashSession(1).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/cash-sessions/current`,
    );
    expect(request.request.method).toBe('GET');
    request.flush(null, { status: 204, statusText: 'No Content' });

    expect(received).toBeNull();
  });

  it('opens a cash session with POST and sends the opening amount', () => {
    let received: CashSession | undefined;
    service.openCashSession(1, 100).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/cash-sessions`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ openingAmount: 100 });
    request.flush(openSession);

    expect(received).toEqual(openSession);
  });

  it('closes a cash session with POST and sends the counted amount', () => {
    const closed: CashSession = {
      ...openSession,
      expectedAmount: 120,
      countedAmount: 90,
      difference: -30,
      closedAt: '2026-01-01T20:00:00Z',
    };

    let received: CashSession | undefined;
    service.closeCashSession(1, 3, 90).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/cash-sessions/3/close`,
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ countedAmount: 90 });
    request.flush(closed);

    expect(received).toEqual(closed);
  });
});
