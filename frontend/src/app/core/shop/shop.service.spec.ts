import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { Shop } from './shop-context.service';
import { ShopService } from './shop.service';

describe('ShopService', () => {
  let service: ShopService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ShopService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('gets the shop details with GET', () => {
    const shop: Shop = {
      id: 1,
      name: 'Bodega de Prueba',
      address: 'Av. Siempre Viva 123',
      phone: '999888777',
      active: true,
      usesCashDrawer: true,
    };

    let received: Shop | undefined;
    service.getShop(1).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1`);
    expect(request.request.method).toBe('GET');
    request.flush(shop);

    expect(received).toEqual(shop);
  });
});
