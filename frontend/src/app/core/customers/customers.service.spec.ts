import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { Customer, CustomersService } from './customers.service';

describe('CustomersService', () => {
  let service: CustomersService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(CustomersService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('lists the customers of a shop with GET', () => {
    const customers: Customer[] = [
      { id: 7, name: 'Ana Perez', phone: '+51999888777', active: true },
      { id: 8, name: 'Luis Gomez', phone: null, active: false },
    ];

    let received: Customer[] | undefined;
    service.listCustomers(1).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/customers`);
    expect(request.request.method).toBe('GET');
    request.flush(customers);

    expect(received).toEqual(customers);
  });
});
