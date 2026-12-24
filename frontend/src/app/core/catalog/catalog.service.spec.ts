import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { environment } from '../../../environments/environment';
import {
  CatalogProduct,
  CatalogProductInput,
  CatalogService,
  Product,
  ProductInput,
} from './catalog.service';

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
        category: { id: 1, name: 'Bebidas' },
        barcode: '7501055300075',
        unit: 'UNIT',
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
    const input: ProductInput = {
      name: 'Arroz',
      categoryId: 2,
      barcode: null,
      unit: 'KG',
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
    request.flush({
      id: 7,
      name: 'Arroz',
      category: { id: 2, name: 'Abarrotes' },
      barcode: null,
      unit: 'KG',
      salePrice: 4.5,
      costPrice: 3,
      active: true,
    });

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

  it('looks up a barcode with URL-encoded path segment', () => {
    const found: CatalogProduct = {
      id: 4,
      barcode: '7501055300075',
      name: 'Coca Cola',
      category: { id: 1, name: 'Bebidas' },
    };

    let received: CatalogProduct | undefined;
    service.lookupBarcode('750 105/5300').subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/catalog/barcodes/750%20105%2F5300`,
    );
    expect(request.request.method).toBe('GET');
    request.flush(found);

    expect(received).toEqual(found);
  });

  it('lists catalog products without query parameter when query is omitted', () => {
    const products: CatalogProduct[] = [
      {
        id: 1,
        barcode: '7501055300075',
        name: 'Coca Cola',
        category: { id: 1, name: 'Bebidas' },
      },
    ];

    let received: CatalogProduct[] | undefined;
    service.listCatalogProducts().subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(request.request.method).toBe('GET');
    request.flush(products);

    expect(received).toEqual(products);
  });

  it('lists catalog products without query parameter when query is blank', () => {
    service.listCatalogProducts('   ').subscribe();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(request.request.method).toBe('GET');
    expect(request.request.params.has('query')).toBe(false);
    request.flush([]);
  });

  it('lists catalog products sending a trimmed, URL-encoded query parameter', () => {
    const products: CatalogProduct[] = [
      { id: 2, barcode: '7501055300075', name: 'Coca Cola', category: null },
    ];

    let received: CatalogProduct[] | undefined;
    service.listCatalogProducts('  coca cola  ').subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/admin/catalog-products?query=coca%20cola`,
    );
    expect(request.request.method).toBe('GET');
    request.flush(products);

    expect(received).toEqual(products);
  });

  it('creates a catalog product with POST and sends the input body', () => {
    const input: CatalogProductInput = {
      barcode: '7501055300075',
      name: 'Coca Cola',
      categoryId: 1,
    };
    const created: CatalogProduct = {
      id: 8,
      barcode: '7501055300075',
      name: 'Coca Cola',
      category: { id: 1, name: 'Bebidas' },
    };

    let received: CatalogProduct | undefined;
    service.createCatalogProduct(input).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual(input);
    request.flush(created);

    expect(received).toEqual(created);
  });

  it('updates a catalog product with PUT and sends the input body', () => {
    const input: CatalogProductInput = {
      barcode: '7501055300075',
      name: 'Coca Cola Zero',
      categoryId: null,
    };
    const updated: CatalogProduct = {
      id: 8,
      barcode: '7501055300075',
      name: 'Coca Cola Zero',
      category: null,
    };

    let received: CatalogProduct | undefined;
    service.updateCatalogProduct(8, input).subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products/8`);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual(input);
    request.flush(updated);

    expect(received).toEqual(updated);
  });
});
