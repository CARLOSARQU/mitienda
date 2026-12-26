import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { Category, Product } from '../../core/catalog/catalog.service';
import { Membership, ShopContextService } from '../../core/shop/shop-context.service';
import { Products } from './products';

describe('Products', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<Products>;

  const ownerMembership: Membership = {
    shopId: 1,
    shopName: 'Bodega de Prueba',
    role: 'OWNER',
  };

  const categories: Category[] = [{ id: 2, name: 'Abarrotes' }];

  const product: Product = {
    id: 1,
    name: 'Coca Cola',
    category: { id: 2, name: 'Abarrotes' },
    barcode: '7501055300075',
    unit: 'UNIT',
    salePrice: 3.5,
    costPrice: 2,
    active: true,
  };

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [Products],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  interface LoadOptions {
    products?: Product[];
    role?: Membership['role'];
  }

  function createComponent(options: LoadOptions = {}): void {
    const shopContext = TestBed.inject(ShopContextService);
    shopContext.select(1);
    shopContext.loadShops().subscribe();

    fixture = TestBed.createComponent(Products);
    fixture.detectChanges();

    const meRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/me/shops`);
    expect(meRequest.request.method).toBe('GET');
    meRequest.flush([{ ...ownerMembership, role: options.role ?? 'OWNER' }]);

    const productsRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/products`);
    expect(productsRequest.request.method).toBe('GET');
    const loadedProducts = options.products ?? [];
    productsRequest.flush(loadedProducts);

    const categoriesRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`);
    expect(categoriesRequest.request.method).toBe('GET');
    categoriesRequest.flush(categories);

    for (const item of loadedProducts) {
      const stockRequest = httpMock.expectOne(
        `${environment.apiUrl}/api/v1/shops/1/products/${item.id}/stock`,
      );
      expect(stockRequest.request.method).toBe('GET');
      stockRequest.flush({ productId: item.id, balance: 10 });
    }

    fixture.detectChanges();
  }

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  it('rejects prices with more than 9 integer digits without calling the API', () => {
    createComponent();
    const component = fixture.componentInstance;

    component.openCreate();
    fixture.detectChanges();

    const salePriceInput = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '#product-sale-price',
    );
    const costPriceInput = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '#product-cost-price',
    );
    expect(salePriceInput?.max).toBe('999999999');
    expect(costPriceInput?.max).toBe('999999999');

    component.productForm.patchValue({
      name: 'Café',
      categoryId: 2,
      unit: 'UNIT',
      salePrice: 1_000_000_000,
      costPrice: null,
    });
    component.submitProduct();
    fixture.detectChanges();

    expect(component.productForm.controls.salePrice.hasError('pattern')).toBe(true);
    expect(component.productForm.controls.salePrice.valid).toBe(false);
    expect(text()).toContain('El precio admite hasta 9 dígitos enteros y 2 decimales.');
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/products`);

    component.productForm.patchValue({
      salePrice: 999_999_999.99,
      costPrice: 1_000_000_000,
    });
    component.submitProduct();
    fixture.detectChanges();

    expect(component.productForm.controls.salePrice.valid).toBe(true);
    expect(component.productForm.controls.costPrice.hasError('pattern')).toBe(true);
    expect(component.productForm.controls.costPrice.valid).toBe(false);
    expect(text()).toContain('El precio admite hasta 9 dígitos enteros y 2 decimales.');
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/products`);
  });

  it('accepts a 9-digit price and sends categoryId and unit when creating', () => {
    createComponent();
    const component = fixture.componentInstance;

    component.openCreate();
    component.productForm.patchValue({
      barcode: '',
      name: 'Papa',
      categoryId: 2,
      unit: 'KG',
      salePrice: 999_999_999.99,
      costPrice: 999_999_999,
      active: true,
    });
    component.submitProduct();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/products`);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual({
      name: 'Papa',
      categoryId: 2,
      barcode: null,
      unit: 'KG',
      salePrice: 999_999_999.99,
      costPrice: 999_999_999,
    });
    createRequest.flush({
      id: 2,
      name: 'Papa',
      category: categories[0],
      barcode: null,
      unit: 'KG',
      salePrice: 999_999_999.99,
      costPrice: 999_999_999,
      active: true,
    } satisfies Product);
    fixture.detectChanges();

    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/products`);
    expect(reloadRequest.request.method).toBe('GET');
    reloadRequest.flush([]);
    fixture.detectChanges();

    expect(component.productPanelOpen()).toBe(false);
  });

  it('rejects a stock movement quantity over 999,999,999', () => {
    createComponent({ products: [product] });
    const component = fixture.componentInstance;

    component.openStock(product);
    fixture.detectChanges();
    expect(component.stockTarget()).toEqual(product);

    component.movementForm.patchValue({
      movementType: 'INITIAL',
      quantity: 1_000_000_000,
      note: '',
    });
    component.submitMovement();
    fixture.detectChanges();

    expect(component.movementError()).toBe('La cantidad admite hasta 9 dígitos.');
    expect(text()).toContain('La cantidad admite hasta 9 dígitos.');
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/products/1/stock-movements`);

    component.movementForm.patchValue({
      movementType: 'ADJUSTMENT',
      quantity: -1_000_000_000,
    });
    component.submitMovement();
    fixture.detectChanges();

    expect(component.movementError()).toBe('La cantidad admite hasta 9 dígitos.');
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/products/1/stock-movements`);
  });
});
