import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { environment } from '../../../environments/environment';
import { CatalogProduct, Category } from '../../core/catalog/catalog.service';
import { BarcodeScanner } from '../../shared/barcode-scanner/barcode-scanner';
import { MasterCatalog } from './master-catalog';

describe('MasterCatalog', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<MasterCatalog>;

  const categories: Category[] = [
    { id: 1, name: 'Bebidas' },
    { id: 2, name: 'Abarrotes' },
  ];

  const catalogProducts: CatalogProduct[] = [
    {
      id: 1,
      barcode: '7501055300075',
      name: 'Coca Cola',
      category: { id: 1, name: 'Bebidas' },
    },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [MasterCatalog],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(MasterCatalog);
    fixture.detectChanges();
  });

  afterEach(() => {
    httpMock.verify();
  });

  function flushCategories(list: Category[] = categories): void {
    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`);
    expect(request.request.method).toBe('GET');
    request.flush(list);
  }

  function flushCatalogProducts(list: CatalogProduct[] = catalogProducts): void {
    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(request.request.method).toBe('GET');
    request.flush(list);
  }

  it('loads and renders the catalog products on init', () => {
    flushCategories();
    flushCatalogProducts();
    fixture.detectChanges();

    const content = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(content).toContain('Coca Cola');
    expect(content).toContain('7501055300075');
    expect(content).toContain('Bebidas');
  });

  it('shows the API error detail when loading fails', () => {
    flushCategories();
    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`)
      .flush({ detail: 'Catalog unavailable' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    const content = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(content).toContain('Catalog unavailable');
  });

  it('keeps working when loading categories fails', () => {
    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/categories`)
      .flush({ detail: 'Categories unavailable' }, { status: 500, statusText: 'Server Error' });
    flushCatalogProducts();
    fixture.detectChanges();

    const component = fixture.componentInstance;
    expect(component.categories()).toEqual([]);
    expect((fixture.nativeElement as HTMLElement).textContent ?? '').toContain('Coca Cola');
  });

  it('searches catalog products with the trimmed query', () => {
    flushCategories();
    flushCatalogProducts([]);

    fixture.componentInstance.searchForm.setValue({ query: '  coca cola  ' });
    fixture.componentInstance.search();

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/admin/catalog-products?query=coca%20cola`,
    );
    expect(request.request.method).toBe('GET');
    request.flush(catalogProducts);
    expect(fixture.componentInstance.activeQuery()).toBe('coca cola');
  });

  it('renders a category select with the loaded categories', () => {
    flushCategories();
    flushCatalogProducts([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    fixture.detectChanges();

    const options = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLOptionElement>(
        '#catalog-category option',
      ),
    ).map((option) => option.textContent?.trim());
    expect(options).toEqual(['Sin categoría', 'Bebidas', 'Abarrotes']);
  });

  it('creates a product, closes the panel and reloads the list', () => {
    flushCategories();
    flushCatalogProducts([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.productForm.setValue({
      barcode: '7501055300075',
      name: 'Coca Cola',
      categoryId: 1,
    });
    component.submit();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual({
      barcode: '7501055300075',
      name: 'Coca Cola',
      categoryId: 1,
    });
    createRequest.flush(catalogProducts[0]);

    expect(component.panelOpen()).toBe(false);
    expect(component.saving()).toBe(false);

    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(reloadRequest.request.method).toBe('GET');
    reloadRequest.flush(catalogProducts);
  });

  it('shows the API error detail when creating fails and keeps the panel open', () => {
    flushCategories();
    flushCatalogProducts([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.productForm.setValue({
      barcode: '7501055300075',
      name: 'Coca Cola',
      categoryId: null,
    });
    component.submit();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(createRequest.request.body).toEqual({
      barcode: '7501055300075',
      name: 'Coca Cola',
      categoryId: null,
    });
    createRequest.flush(
      { detail: 'Barcode already exists' },
      { status: 400, statusText: 'Bad Request' },
    );

    expect(component.saving()).toBe(false);
    expect(component.panelOpen()).toBe(true);
    expect(component.formError()).toBe('Barcode already exists');
  });

  it('edits a product with PUT prefilled from the row', () => {
    flushCategories();
    flushCatalogProducts();
    const component = fixture.componentInstance;

    component.openEdit(catalogProducts[0]);
    expect(component.productForm.getRawValue()).toEqual({
      barcode: '7501055300075',
      name: 'Coca Cola',
      categoryId: 1,
    });

    component.productForm.patchValue({ name: 'Coca Cola Zero' });
    component.submit();

    const updateRequest = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/admin/catalog-products/1`,
    );
    expect(updateRequest.request.method).toBe('PUT');
    expect(updateRequest.request.body).toEqual({
      barcode: '7501055300075',
      name: 'Coca Cola Zero',
      categoryId: 1,
    });
    updateRequest.flush({
      id: 1,
      barcode: '7501055300075',
      name: 'Coca Cola Zero',
      category: { id: 1, name: 'Bebidas' },
    });

    expect(component.panelOpen()).toBe(false);
    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    reloadRequest.flush([]);
  });

  it('rejects a barcode outside 8-14 digits without calling the API', () => {
    flushCategories();
    flushCatalogProducts([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.productForm.setValue({ barcode: '123', name: 'Coca Cola', categoryId: null });
    component.submit();

    expect(component.productForm.controls.barcode.invalid).toBe(true);
    expect(component.panelOpen()).toBe(true);
  });

  it('opens the camera scanner and fills the barcode from a detected code', () => {
    flushCategories();
    flushCatalogProducts([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    fixture.detectChanges();

    const scanButton = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('button'),
    ).find((button) => button.textContent?.trim() === 'Escanear');
    expect(scanButton).toBeTruthy();
    scanButton?.click();
    fixture.detectChanges();

    expect(component.scannerOpen()).toBe(true);
    const scanner = fixture.debugElement.query(By.directive(BarcodeScanner))
      .componentInstance as BarcodeScanner;
    scanner.detected.emit(' 7501055300075 ');
    fixture.detectChanges();

    expect(component.scannerOpen()).toBe(false);
    expect(component.productForm.controls.barcode.value).toBe('7501055300075');
    expect(component.productForm.controls.barcode.valid).toBe(true);
  });

  it('closes the scanner when the user cancels', () => {
    flushCategories();
    flushCatalogProducts([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.openScanner();
    fixture.detectChanges();

    const scanner = fixture.debugElement.query(By.directive(BarcodeScanner))
      .componentInstance as BarcodeScanner;
    scanner.closed.emit();
    fixture.detectChanges();

    expect(component.scannerOpen()).toBe(false);
  });

  it('prevents Enter in the barcode input from submitting the form', () => {
    flushCategories();
    flushCatalogProducts([]);
    const component = fixture.componentInstance;
    component.toggleCreate();
    fixture.detectChanges();

    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '#catalog-barcode',
    );
    const event = new KeyboardEvent('keydown', { key: 'Enter', cancelable: true });
    input?.dispatchEvent(event);

    expect(event.defaultPrevented).toBe(true);
  });
});
