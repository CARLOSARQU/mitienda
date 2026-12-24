import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { environment } from '../../../environments/environment';
import { CatalogService, Product } from './catalog.service';

describe('CatalogService', () => {
  let service: CatalogService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    service = TestBed.inject(CatalogService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('lists the products of a shop with GET', () => {
    const products: Product[] = [
      {
        id: 1,
        name: 'Coca Cola',
        category: 'Bebidas',
        salePrice: 3.5,
        costPrice: 2,
        active: true,
      },
    ];

    let received: Product[] | undefined;
    service.listProducts(1).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/products`);
    expect(request.request.method).toBe('GET');
    request.flush(products);

    expect(received).toEqual(products);
  });

  it('creates a product with POST and sends the input body', () => {
    const input = {
      name: 'Arroz',
      category: 'Abarrotes',
      salePrice: 4.5,
      costPrice: 3,
      active: true,
    };
    let completed = false;
    service.createProduct(1, input).subscribe(() => {
      completed = true;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/products`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(input);
    request.flush({ id: 7, ...input });

    expect(completed).toBe(true);
  });

  it('registers a stock movement with POST to /stock-movements', () => {
    const input = { movementType: 'PURCHASE' as const, quantity: 5, note: 'Compra semanal' };
    let completed = false;
    service.registerMovement(1, 9, input).subscribe(() => {
      completed = true;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/products/9/stock-movements`,
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(input);
    request.flush({
      id: 3,
      movementType: 'PURCHASE',
      quantity: 5,
      note: 'Compra semanal',
      createdAt: '2026-01-01T00:00:00Z',
    });

    expect(completed).toBe(true);
  });
});
