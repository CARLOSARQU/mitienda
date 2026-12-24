import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { AdminShop, AdminShopInput, AdminShopsService } from './admin-shops.service';

describe('AdminShopsService', () => {
  let service: AdminShopsService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AdminShopsService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('lists shops with GET', () => {
    const shops: AdminShop[] = [
      {
        id: 1,
        name: 'Tienda Centro',
        usesCashDrawer: true,
        active: true,
        owners: [{ id: 10, phone: '999888777', fullName: 'Ana Perez', email: null }],
      },
    ];

    let received: AdminShop[] | undefined;
    service.listShops().subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(request.request.method).toBe('GET');
    request.flush(shops);

    expect(received).toEqual(shops);
  });

  it('creates a shop with POST and sends the input body', () => {
    const input: AdminShopInput = {
      name: 'Tienda Norte',
      usesCashDrawer: false,
      owner: {
        phone: '999111222',
        fullName: 'Luis Gomez',
        email: 'luis@example.com',
        password: 'secret123',
      },
    };
    const created: AdminShop = {
      id: 2,
      name: input.name,
      usesCashDrawer: input.usesCashDrawer,
      active: true,
      owners: [
        {
          id: 11,
          phone: input.owner.phone,
          fullName: input.owner.fullName,
          email: 'luis@example.com',
        },
      ],
    };

    let received: AdminShop | undefined;
    service.createShop(input).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(input);
    request.flush(created);

    expect(received).toEqual(created);
  });
});
