import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { CreditMovement, CustomerDebt, CreditService } from './credit.service';

describe('CreditService', () => {
  let service: CreditService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(CreditService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('gets a customer debt with GET', () => {
    const debt: CustomerDebt = { customerId: 7, balance: 25.5 };

    let received: CustomerDebt | undefined;
    service.getDebt(1, 7).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/customers/7/debt`);
    expect(request.request.method).toBe('GET');
    request.flush(debt);

    expect(received).toEqual(debt);
  });

  it('lists the customer movements with GET', () => {
    const movements: CreditMovement[] = [
      {
        id: 10,
        movementType: 'PAYMENT',
        amount: -10,
        paymentMethod: 'YAPE',
        saleId: null,
        note: 'Abono',
        createdAt: '2026-01-02T10:00:00Z',
      },
      {
        id: 9,
        movementType: 'CHARGE',
        amount: 35.5,
        paymentMethod: null,
        saleId: 12,
        note: 'Credit sale 12',
        createdAt: '2026-01-01T10:00:00Z',
      },
    ];

    let received: CreditMovement[] | undefined;
    service.listMovements(1, 7).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/customers/7/movements`,
    );
    expect(request.request.method).toBe('GET');
    request.flush(movements);

    expect(received).toEqual(movements);
  });

  it('registers a payment with POST including the trimmed note', () => {
    const movement: CreditMovement = {
      id: 11,
      movementType: 'PAYMENT',
      amount: -10.5,
      paymentMethod: 'YAPE',
      saleId: null,
      note: 'Abono parcial',
      createdAt: '2026-01-02T11:00:00Z',
    };

    let received: CreditMovement | undefined;
    service
      .registerPayment(1, 7, { amount: 10.5, paymentMethod: 'YAPE', note: '  Abono parcial  ' })
      .subscribe((result) => {
        received = result;
      });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/customers/7/payments`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      amount: 10.5,
      paymentMethod: 'YAPE',
      note: 'Abono parcial',
    });
    request.flush(movement);

    expect(received).toEqual(movement);
  });

  it('omits a blank note when registering a payment', () => {
    service.registerPayment(1, 7, { amount: 10.5, paymentMethod: 'CASH', note: '   ' }).subscribe();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/customers/7/payments`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      amount: 10.5,
      paymentMethod: 'CASH',
    });
    request.flush({
      id: 12,
      movementType: 'PAYMENT',
      amount: -10.5,
      paymentMethod: 'CASH',
      saleId: null,
      note: null,
      createdAt: '2026-01-02T11:00:00Z',
    });
  });
});
