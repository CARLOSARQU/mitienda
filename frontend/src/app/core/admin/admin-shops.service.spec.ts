import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import {
  AdminShop,
  AdminShopInput,
  AdminShopOwner,
  AdminShopOwnerInput,
  AdminShopsService,
  AdminShopUpdateInput,
} from './admin-shops.service';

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
        address: 'Av. Principal 123',
        phone: '+51999888777',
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
      address: null,
      phone: null,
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

  it('updates a shop with PUT and sends the input body', () => {
    const input: AdminShopUpdateInput = {
      name: 'Tienda Centro',
      address: 'Jr. Lima 456',
      phone: '+51999111222',
      usesCashDrawer: false,
    };
    const updated: AdminShop = {
      id: 1,
      name: input.name,
      address: 'Jr. Lima 456',
      phone: '+51999111222',
      usesCashDrawer: input.usesCashDrawer,
      active: true,
      owners: [],
    };

    let received: AdminShop | undefined;
    service.updateShop(1, input).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops/1`);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual(input);
    request.flush(updated);

    expect(received).toEqual(updated);
  });

  it('adds an owner with POST and sends the input body', () => {
    const input: AdminShopOwnerInput = {
      phone: '998887776',
      fullName: 'Rosa Diaz',
      email: 'rosa@example.com',
      password: 'secret123',
    };
    const created: AdminShopOwner = {
      id: 12,
      phone: input.phone,
      fullName: input.fullName,
      email: 'rosa@example.com',
    };

    let received: AdminShopOwner | undefined;
    service.addOwner(1, input).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops/1/owners`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(input);
    request.flush(created, { status: 201, statusText: 'Created' });

    expect(received).toEqual(created);
  });

  it('resets an owner password with POST and sends the password body', () => {
    let completed = false;
    service.resetOwnerPassword(1, 10, 'nueva123').subscribe(() => {
      completed = true;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/admin/shops/1/owners/10/reset-password`,
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ password: 'nueva123' });
    request.flush(null, { status: 204, statusText: 'No Content' });

    expect(completed).toBe(true);
  });
});
