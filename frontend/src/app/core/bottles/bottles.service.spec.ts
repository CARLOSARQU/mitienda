import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { BottleBalance, BottleMovement, BottlesService } from './bottles.service';

describe('BottlesService', () => {
  let service: BottlesService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(BottlesService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('gets the customer bottle balance with GET', () => {
    const balance: BottleBalance = { customerId: 7, bottlesHeld: 3, depositHeld: 15 };

    let received: BottleBalance | undefined;
    service.getBalance(1, 7).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/customers/7/bottles`);
    expect(request.request.method).toBe('GET');
    request.flush(balance);

    expect(received).toEqual(balance);
  });

  it('lists the customer bottle movements with GET', () => {
    const movements: BottleMovement[] = [
      {
        id: 11,
        movementType: 'RETURNED',
        bottleQty: -1,
        depositAmount: -5,
        note: 'Devolución parcial',
        createdAt: '2026-01-02T10:00:00Z',
      },
      {
        id: 10,
        movementType: 'OUT',
        bottleQty: 3,
        depositAmount: 15,
        note: null,
        createdAt: '2026-01-01T10:00:00Z',
      },
    ];

    let received: BottleMovement[] | undefined;
    service.listMovements(1, 7).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/customers/7/bottle-movements`,
    );
    expect(request.request.method).toBe('GET');
    request.flush(movements);

    expect(received).toEqual(movements);
  });

  it('registers an OUT movement with POST including the trimmed note', () => {
    const movement: BottleMovement = {
      id: 12,
      movementType: 'OUT',
      bottleQty: 3,
      depositAmount: 15,
      note: 'Nuevas botellas',
      createdAt: '2026-01-02T11:00:00Z',
    };

    let received: BottleMovement | undefined;
    service
      .registerMovement(1, 7, {
        movementType: 'OUT',
        bottleQty: 3,
        depositAmount: 15,
        note: '  Nuevas botellas  ',
      })
      .subscribe((result) => {
        received = result;
      });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/customers/7/bottle-movements`,
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      movementType: 'OUT',
      bottleQty: 3,
      depositAmount: 15,
      note: 'Nuevas botellas',
    });
    request.flush(movement);

    expect(received).toEqual(movement);
  });

  it('defaults a missing deposit to zero and omits a blank note', () => {
    service
      .registerMovement(1, 7, { movementType: 'RETURNED', bottleQty: 1, note: '   ' })
      .subscribe();

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/customers/7/bottle-movements`,
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      movementType: 'RETURNED',
      bottleQty: 1,
      depositAmount: 0,
    });
    request.flush({
      id: 13,
      movementType: 'RETURNED',
      bottleQty: -1,
      depositAmount: 0,
      note: null,
      createdAt: '2026-01-02T11:00:00Z',
    });
  });

  it('sends a null deposit as zero', () => {
    service
      .registerMovement(1, 7, { movementType: 'OUT', bottleQty: 2, depositAmount: null })
      .subscribe();

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/customers/7/bottle-movements`,
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      movementType: 'OUT',
      bottleQty: 2,
      depositAmount: 0,
    });
    request.flush({
      id: 14,
      movementType: 'OUT',
      bottleQty: 2,
      depositAmount: 0,
      note: null,
      createdAt: '2026-01-02T11:00:00Z',
    });
  });
});
