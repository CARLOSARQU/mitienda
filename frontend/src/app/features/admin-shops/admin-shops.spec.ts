import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { AdminShop } from '../../core/admin/admin-shops.service';
import { AdminShops } from './admin-shops';

describe('AdminShops', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<AdminShops>;

  const shops: AdminShop[] = [
    {
      id: 1,
      name: 'Tienda Centro',
      usesCashDrawer: true,
      active: true,
      owners: [
        {
          id: 10,
          phone: '999888777',
          fullName: 'Ana Perez',
          email: 'ana@example.com',
        },
      ],
    },
  ];

  const validForm = {
    name: 'Tienda Norte',
    usesCashDrawer: true,
    owner: {
      phone: '999111222',
      fullName: 'Luis Gomez',
      email: 'luis@example.com',
      password: 'secret123',
    },
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AdminShops],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(AdminShops);
    fixture.detectChanges();
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('loads and renders shops with their owners on init', () => {
    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(request.request.method).toBe('GET');
    request.flush(shops);
    fixture.detectChanges();

    const content = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(content).toContain('Tienda Centro');
    expect(content).toContain('Caja');
    expect(content).toContain('Ana Perez · 999888777');
  });

  it('shows the empty state when there are no shops', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush([]);
    fixture.detectChanges();

    const content = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(content).toContain('Todavía no hay tiendas.');
  });

  it('shows the API error detail when loading fails and reloads on retry', () => {
    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/admin/shops`)
      .flush({ detail: 'Shops unavailable' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.textContent ?? '').toContain('Shops unavailable');

    const retry = Array.from(element.querySelectorAll('button')).find(
      (button) => button.textContent?.trim() === 'Reintentar',
    );
    retry!.click();
    fixture.detectChanges();

    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(reloadRequest.request.method).toBe('GET');
    reloadRequest.flush(shops);
  });

  it('creates a shop, closes the panel, resets the form and reloads the list', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.shopForm.setValue({
      name: '  Tienda Norte  ',
      usesCashDrawer: false,
      owner: {
        phone: ' 999111222 ',
        fullName: ' Luis Gomez ',
        email: ' luis@example.com ',
        password: 'secret123',
      },
    });
    component.submit();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual({
      name: 'Tienda Norte',
      usesCashDrawer: false,
      owner: {
        phone: '999111222',
        fullName: 'Luis Gomez',
        email: 'luis@example.com',
        password: 'secret123',
      },
    });
    createRequest.flush({
      id: 2,
      name: 'Tienda Norte',
      usesCashDrawer: false,
      active: true,
      owners: [],
    });

    expect(component.panelOpen()).toBe(false);
    expect(component.saving()).toBe(false);
    expect(component.shopForm.getRawValue()).toEqual({
      name: '',
      usesCashDrawer: true,
      owner: { phone: '', fullName: '', email: '', password: '' },
    });

    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(reloadRequest.request.method).toBe('GET');
    reloadRequest.flush(shops);
  });

  it('shows the API error detail when creating fails and keeps the panel open', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.shopForm.setValue(validForm);
    component.submit();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    createRequest.flush(
      { detail: 'Phone already registered' },
      { status: 400, statusText: 'Bad Request' },
    );

    expect(component.saving()).toBe(false);
    expect(component.panelOpen()).toBe(true);
    expect(component.formError()).toBe('Phone already registered');

    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent ?? '').toContain(
      'Phone already registered',
    );
  });

  it('blocks the POST when the form is invalid and marks controls touched', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.shopForm.setValue({
      name: 'Tienda Norte',
      usesCashDrawer: true,
      owner: {
        phone: '',
        fullName: 'Luis Gomez',
        email: '',
        password: 'short',
      },
    });
    component.submit();

    expect(component.shopForm.invalid).toBe(true);
    expect(component.shopForm.controls.owner.controls.phone.touched).toBe(true);
    expect(component.shopForm.controls.owner.controls.password.touched).toBe(true);
    expect(component.panelOpen()).toBe(true);
    expect(component.saving()).toBe(false);
    httpMock.expectNone(`${environment.apiUrl}/api/v1/admin/shops`);
  });

  it('rejects a malformed email without calling the API', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.shopForm.setValue({
      ...validForm,
      owner: { ...validForm.owner, email: 'not-an-email' },
    });
    component.submit();

    expect(component.shopForm.controls.owner.controls.email.invalid).toBe(true);
    expect(component.panelOpen()).toBe(true);
    httpMock.expectNone(`${environment.apiUrl}/api/v1/admin/shops`);
  });

  it('sends a blank email as null', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush([]);
    const component = fixture.componentInstance;

    component.toggleCreate();
    component.shopForm.setValue({
      ...validForm,
      owner: { ...validForm.owner, email: '   ' },
    });
    component.submit();

    const createRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual({
      name: 'Tienda Norte',
      usesCashDrawer: true,
      owner: {
        phone: '999111222',
        fullName: 'Luis Gomez',
        email: null,
        password: 'secret123',
      },
    });
    createRequest.flush({
      id: 2,
      name: 'Tienda Norte',
      usesCashDrawer: true,
      active: true,
      owners: [],
    });

    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
  });
});
