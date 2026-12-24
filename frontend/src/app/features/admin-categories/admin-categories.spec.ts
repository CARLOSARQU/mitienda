import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { Category } from '../../core/catalog/catalog.service';
import { AdminCategories } from './admin-categories';

describe('AdminCategories', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<AdminCategories>;

  const categories: Category[] = [
    { id: 2, name: 'Bebidas' },
    { id: 1, name: 'Abarrotes' },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AdminCategories],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(AdminCategories);
    fixture.detectChanges();
  });

  afterEach(() => {
    httpMock.verify();
  });

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  it('loads and renders the categories ordered by name on init', () => {
    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`);
    expect(request.request.method).toBe('GET');
    request.flush(categories);
    fixture.detectChanges();

    const content = text();
    expect(content).toContain('Abarrotes');
    expect(content).toContain('Bebidas');
    expect(content.indexOf('Abarrotes')).toBeLessThan(content.indexOf('Bebidas'));
  });

  it('creates a category with POST and reloads the list', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.categoryForm.setValue({ name: '  Lácteos  ' });
    component.submit();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/categories`);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual({ name: 'Lácteos' });
    createRequest.flush({ id: 3, name: 'Lácteos' });

    expect(component.panelOpen()).toBe(false);
    expect(component.saving()).toBe(false);

    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`);
    expect(reloadRequest.request.method).toBe('GET');
    reloadRequest.flush([...categories, { id: 3, name: 'Lácteos' }]);
    fixture.detectChanges();

    expect(text()).toContain('Lácteos');
  });

  it('shows the API error detail when creating fails and keeps the panel open', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.categoryForm.setValue({ name: 'Bebidas' });
    component.submit();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/categories`);
    createRequest.flush(
      { detail: 'A category with this name already exists' },
      { status: 400, statusText: 'Bad Request' },
    );

    expect(component.saving()).toBe(false);
    expect(component.panelOpen()).toBe(true);
    expect(component.formError()).toBe('A category with this name already exists');

    fixture.detectChanges();
    expect(text()).toContain('A category with this name already exists');
  });

  it('renames a category with PUT prefilled from the row', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`).flush(categories);
    const component = fixture.componentInstance;

    component.openEdit(categories[0]);
    expect(component.categoryForm.getRawValue()).toEqual({ name: 'Bebidas' });

    component.categoryForm.setValue({ name: '  Bebidas frías  ' });
    component.submit();

    const updateRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/categories/2`);
    expect(updateRequest.request.method).toBe('PUT');
    expect(updateRequest.request.body).toEqual({ name: 'Bebidas frías' });
    updateRequest.flush({ id: 2, name: 'Bebidas frías' });

    expect(component.panelOpen()).toBe(false);

    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`);
    expect(reloadRequest.request.method).toBe('GET');
    reloadRequest.flush([
      { id: 1, name: 'Abarrotes' },
      { id: 2, name: 'Bebidas frías' },
    ]);
  });

  it('blocks the POST when the name is blank and marks the control touched', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.categoryForm.setValue({ name: '   ' });
    component.submit();

    expect(component.categoryForm.invalid).toBe(true);
    expect(component.categoryForm.controls.name.touched).toBe(true);
    expect(component.panelOpen()).toBe(true);
    expect(component.saving()).toBe(false);
    httpMock.expectNone(`${environment.apiUrl}/api/v1/admin/categories`);
  });

  it('opens the create panel from the Nueva categoría button', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/categories`).flush([]);
    fixture.detectChanges();

    const button = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button'),
    ).find((candidate) => candidate.textContent?.trim() === 'Nueva categoría');
    button!.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.panelOpen()).toBe(true);
    expect(text()).toContain('Nueva categoría');
    expect((fixture.nativeElement as HTMLElement).querySelector('#category-name')).not.toBeNull();
  });
});
