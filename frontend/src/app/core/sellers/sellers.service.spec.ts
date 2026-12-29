import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { SellersService } from './sellers.service';

describe('SellersService', () => {
  let httpMock: HttpTestingController;
  let service: SellersService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    httpMock = TestBed.inject(HttpTestingController);
    service = TestBed.inject(SellersService);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('lists the sellers of a shop', () => {
    const sellers = [
      { id: 5, phone: '+51999888777', fullName: 'Ana Vendedora', email: null, active: true },
    ];

    let received: unknown;
    service.listSellers(1).subscribe((value) => {
      received = value;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sellers`);
    expect(request.request.method).toBe('GET');
    request.flush(sellers);

    expect(received).toEqual(sellers);
  });

  it('creates a seller', () => {
    service
      .createSeller(1, {
        phone: '987654321',
        fullName: 'Luis Vendedor',
        email: 'luis@example.com',
        password: 'secret123',
      })
      .subscribe();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sellers`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      phone: '987654321',
      fullName: 'Luis Vendedor',
      email: 'luis@example.com',
      password: 'secret123',
    });
    request.flush({
      id: 5,
      phone: '+51987654321',
      fullName: 'Luis Vendedor',
      email: 'luis@example.com',
      active: true,
    });
  });

  it('resets a seller password', () => {
    let completed = false;
    service.resetSellerPassword(1, 5, 'nuevaClave1').subscribe(() => {
      completed = true;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/sellers/5/reset-password`,
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ password: 'nuevaClave1' });
    request.flush(null, { status: 204, statusText: 'No Content' });

    expect(completed).toBe(true);
  });
});
