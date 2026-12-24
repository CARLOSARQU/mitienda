import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { CatalogProduct } from '../../core/catalog/catalog.service';
import { MasterCatalog } from './master-catalog';

describe('MasterCatalog', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<MasterCatalog>;

  const catalogProducts: CatalogProduct[] = [
    { id: 1, barcode: '7501055300075', name: 'Coca Cola', category: 'Bebidas' },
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

  it('loads and renders the catalog products on init', () => {
    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(request.request.method).toBe('GET');
    request.flush(catalogProducts);
    fixture.detectChanges();

    const content = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(content).toContain('Coca Cola');
    expect(content).toContain('7501055300075');
    expect(content).toContain('Bebidas');
  });

  it('shows the API error detail when loading fails', () => {
    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    request.flush({ detail: 'Catalog unavailable' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    const content = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(content).toContain('Catalog unavailable');
  });

  it('searches catalog products with the trimmed query', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`).flush([]);

    fixture.componentInstance.searchForm.setValue({ query: '  coca cola  ' });
    fixture.componentInstance.search();

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/admin/catalog-products?query=coca%20cola`,
    );
    expect(request.request.method).toBe('GET');
    request.flush(catalogProducts);
    expect(fixture.componentInstance.activeQuery()).toBe('coca cola');
  });

  it('creates a product, closes the panel and reloads the list', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.productForm.setValue({
      barcode: '7501055300075',
      name: 'Coca Cola',
      category: 'Bebidas',
    });
    component.submit();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual({
      barcode: '7501055300075',
      name: 'Coca Cola',
      category: 'Bebidas',
    });
    createRequest.flush(catalogProducts[0]);

    expect(component.panelOpen()).toBe(false);
    expect(component.saving()).toBe(false);

    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(reloadRequest.request.method).toBe('GET');
    reloadRequest.flush(catalogProducts);
  });

  it('shows the API error detail when creating fails and keeps the panel open', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.productForm.setValue({
      barcode: '7501055300075',
      name: 'Coca Cola',
      category: '',
    });
    component.submit();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    expect(createRequest.request.body).toEqual({
      barcode: '7501055300075',
      name: 'Coca Cola',
      category: null,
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
    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`)
      .flush(catalogProducts);
    const component = fixture.componentInstance;

    component.openEdit(catalogProducts[0]);
    expect(component.productForm.getRawValue()).toEqual({
      barcode: '7501055300075',
      name: 'Coca Cola',
      category: 'Bebidas',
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
      category: 'Bebidas',
    });
    updateRequest.flush({
      id: 1,
      barcode: '7501055300075',
      name: 'Coca Cola Zero',
      category: 'Bebidas',
    });

    expect(component.panelOpen()).toBe(false);
    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`);
    reloadRequest.flush([]);
  });

  it('rejects a barcode outside 8-14 digits without calling the API', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/catalog-products`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.productForm.setValue({ barcode: '123', name: 'Coca Cola', category: '' });
    component.submit();

    expect(component.productForm.controls.barcode.invalid).toBe(true);
    expect(component.panelOpen()).toBe(true);
  });
});
