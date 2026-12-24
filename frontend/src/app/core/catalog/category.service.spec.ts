import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { Category } from './catalog.service';
import { CategoryService } from './category.service';

describe('CategoryService', () => {
  let service: CategoryService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(CategoryService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('lists categories with GET', () => {
    const categories: Category[] = [
      { id: 1, name: 'Abarrotes' },
      { id: 2, name: 'Bebidas' },
    ];

    let received: Category[] | undefined;
    service.listCategories().subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`);
    expect(request.request.method).toBe('GET');
    request.flush(categories);

    expect(received).toEqual(categories);
  });

  it('creates a category with POST and sends the name body', () => {
    const created: Category = { id: 3, name: 'Lácteos' };

    let received: Category | undefined;
    service.createCategory('Lácteos').subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/categories`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ name: 'Lácteos' });
    request.flush(created);

    expect(received).toEqual(created);
  });

  it('updates a category with PUT and sends the name body', () => {
    const updated: Category = { id: 3, name: 'Lácteos y huevos' };

    let received: Category | undefined;
    service.updateCategory(3, 'Lácteos y huevos').subscribe((result) => {
      received = result;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/categories/3`);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ name: 'Lácteos y huevos' });
    request.flush(updated);

    expect(received).toEqual(updated);
  });
});
