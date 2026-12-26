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
      address: 'Av. Principal 123',
      phone: '+51999888777',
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

  it('loads and renders shops with their owners, address and phone on init', () => {
    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(request.request.method).toBe('GET');
    request.flush(shops);
    fixture.detectChanges();

    const content = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(content).toContain('Tienda Centro');
    expect(content).toContain('Caja');
    expect(content).toContain('Av. Principal 123');
    expect(content).toContain('+51999888777');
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
      address: null,
      phone: null,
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
      address: null,
      phone: null,
      usesCashDrawer: true,
      active: true,
      owners: [],
    });

    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
  });

  it('opens the edit panel pre-filled from the shop and submits trimmed fields with PUT', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    const element = fixture.nativeElement as HTMLElement;

    const editButton = Array.from(element.querySelectorAll('button')).find(
      (button) => button.textContent?.trim() === 'Editar tienda',
    );
    editButton!.click();
    fixture.detectChanges();

    expect(component.editingShop()).toEqual(shops[0]);
    expect(component.editForm.getRawValue()).toEqual({
      name: 'Tienda Centro',
      address: 'Av. Principal 123',
      phone: '+51999888777',
      usesCashDrawer: true,
    });
    const phoneInput = element.querySelector('#edit-shop-phone') as HTMLInputElement;
    expect(phoneInput.value).toBe('+51999888777');

    component.editForm.setValue({
      name: '  Tienda Sur  ',
      address: '  Jr. Lima 456  ',
      phone: '  +51999111222  ',
      usesCashDrawer: false,
    });
    component.submitEdit();

    const updateRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops/1`);
    expect(updateRequest.request.method).toBe('PUT');
    expect(updateRequest.request.body).toEqual({
      name: 'Tienda Sur',
      address: 'Jr. Lima 456',
      phone: '+51999111222',
      usesCashDrawer: false,
    });
    updateRequest.flush({
      ...shops[0],
      name: 'Tienda Sur',
      address: 'Jr. Lima 456',
      phone: '+51999111222',
      usesCashDrawer: false,
    });

    expect(component.editPanelOpen()).toBe(false);
    expect(component.editSaving()).toBe(false);

    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(reloadRequest.request.method).toBe('GET');
    reloadRequest.flush(shops);
  });

  it('sends null for blank edit address and phone', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openEdit(shops[0]);
    component.editForm.setValue({
      name: '  Tienda Centro  ',
      address: '   ',
      phone: '   ',
      usesCashDrawer: true,
    });
    component.submitEdit();

    const updateRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops/1`);
    expect(updateRequest.request.method).toBe('PUT');
    expect(updateRequest.request.body).toEqual({
      name: 'Tienda Centro',
      address: null,
      phone: null,
      usesCashDrawer: true,
    });
    updateRequest.flush({ ...shops[0], address: null, phone: null });
    expect(component.editPanelOpen()).toBe(false);

    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
  });

  it('blocks the edit PUT when the phone is invalid', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openEdit(shops[0]);
    component.editForm.setValue({
      name: 'Tienda Centro',
      address: 'Av. Principal 123',
      phone: '12345',
      usesCashDrawer: true,
    });
    component.submitEdit();

    expect(component.editForm.controls.phone.invalid).toBe(true);
    expect(component.editForm.controls.phone.touched).toBe(true);
    expect(component.editPanelOpen()).toBe(true);
    httpMock.expectNone(`${environment.apiUrl}/api/v1/admin/shops/1`);

    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent ?? '').toContain(
      'Ingresá un teléfono válido: 9 dígitos, o +51 y 9 dígitos.',
    );
  });

  it('sanitizes the edit phone input to digits with an optional leading plus', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openEdit(shops[0]);
    fixture.detectChanges();

    const input = (fixture.nativeElement as HTMLElement).querySelector(
      '#edit-shop-phone',
    ) as HTMLInputElement;
    input.value = '+51 999-111-222 999';
    input.dispatchEvent(new Event('input'));

    expect(input.value).toBe('+51999111222');
    expect(component.editForm.controls.phone.value).toBe('+51999111222');
  });

  it('shows the API error detail when editing fails and keeps the panel open', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openEdit(shops[0]);
    component.editForm.setValue({
      name: 'Tienda Centro',
      address: 'Av. Principal 123',
      phone: '+51999888777',
      usesCashDrawer: true,
    });
    component.submitEdit();

    const updateRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops/1`);
    updateRequest.flush(
      { detail: 'Shop name is required' },
      { status: 400, statusText: 'Bad Request' },
    );

    expect(component.editSaving()).toBe(false);
    expect(component.editPanelOpen()).toBe(true);
    expect(component.editError()).toBe('Shop name is required');

    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent ?? '').toContain(
      'Shop name is required',
    );
  });

  it('adds an owner with POST, closes the panel and reloads the list', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    const element = fixture.nativeElement as HTMLElement;

    const addOwnerButton = Array.from(element.querySelectorAll('button')).find(
      (button) => button.textContent?.trim() === 'Agregar dueño',
    );
    addOwnerButton!.click();
    fixture.detectChanges();

    expect(component.addOwnerShop()).toEqual(shops[0]);
    component.addOwnerForm.setValue({
      phone: ' 998887776 ',
      fullName: ' Rosa Diaz ',
      email: ' rosa@example.com ',
      password: 'secret123',
    });
    component.submitAddOwner();

    const addRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops/1/owners`);
    expect(addRequest.request.method).toBe('POST');
    expect(addRequest.request.body).toEqual({
      phone: '998887776',
      fullName: 'Rosa Diaz',
      email: 'rosa@example.com',
      password: 'secret123',
    });
    addRequest.flush(
      { id: 11, phone: '998887776', fullName: 'Rosa Diaz', email: 'rosa@example.com' },
      { status: 201, statusText: 'Created' },
    );

    expect(component.addOwnerShop()).toBeNull();
    expect(component.addOwnerSaving()).toBe(false);

    const reloadRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`);
    expect(reloadRequest.request.method).toBe('GET');
    reloadRequest.flush(shops);
  });

  it('sends a blank add owner email as null', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openAddOwner(shops[0]);
    component.addOwnerForm.setValue({
      phone: '998887776',
      fullName: 'Rosa Diaz',
      email: '   ',
      password: 'secret123',
    });
    component.submitAddOwner();

    const addRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops/1/owners`);
    expect(addRequest.request.body).toEqual({
      phone: '998887776',
      fullName: 'Rosa Diaz',
      email: null,
      password: 'secret123',
    });
    addRequest.flush(
      { id: 11, phone: '998887776', fullName: 'Rosa Diaz', email: null },
      { status: 201, statusText: 'Created' },
    );

    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
  });

  it('blocks the add owner POST when the form is invalid and marks controls touched', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openAddOwner(shops[0]);
    component.addOwnerForm.setValue({
      phone: '',
      fullName: '   ',
      email: 'not-an-email',
      password: 'short',
    });
    component.submitAddOwner();

    expect(component.addOwnerForm.invalid).toBe(true);
    expect(component.addOwnerForm.controls.phone.touched).toBe(true);
    expect(component.addOwnerForm.controls.fullName.touched).toBe(true);
    expect(component.addOwnerForm.controls.email.touched).toBe(true);
    expect(component.addOwnerForm.controls.password.touched).toBe(true);
    expect(component.addOwnerShop()).toEqual(shops[0]);
    expect(component.addOwnerSaving()).toBe(false);
    httpMock.expectNone(`${environment.apiUrl}/api/v1/admin/shops/1/owners`);
  });

  it('shows the API error detail when adding an owner fails and keeps the panel open', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openAddOwner(shops[0]);
    component.addOwnerForm.setValue({
      phone: '998887776',
      fullName: 'Rosa Diaz',
      email: 'rosa@example.com',
      password: 'secret123',
    });
    component.submitAddOwner();

    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/admin/shops/1/owners`)
      .flush({ detail: 'Phone already registered' }, { status: 400, statusText: 'Bad Request' });

    expect(component.addOwnerSaving()).toBe(false);
    expect(component.addOwnerShop()).toEqual(shops[0]);
    expect(component.addOwnerError()).toBe('Phone already registered');
  });

  it('resets an owner password and shows the success banner', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    const element = fixture.nativeElement as HTMLElement;

    const resetButton = Array.from(element.querySelectorAll('button')).find(
      (button) => button.textContent?.trim() === 'Cambiar contraseña',
    );
    resetButton!.click();
    fixture.detectChanges();

    expect(component.resetTarget()).toEqual({ shop: shops[0], owner: shops[0].owners[0] });
    expect(element.textContent ?? '').toContain('Ana Perez · 999888777');

    component.resetPasswordForm.setValue({ password: 'nueva123' });
    component.submitReset();

    const resetRequest = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/admin/shops/1/owners/10/reset-password`,
    );
    expect(resetRequest.request.method).toBe('POST');
    expect(resetRequest.request.body).toEqual({ password: 'nueva123' });
    resetRequest.flush(null, { status: 204, statusText: 'No Content' });

    expect(component.resetTarget()).toBeNull();
    expect(component.resetSaving()).toBe(false);
    expect(component.resetSuccess()).toBe('Contraseña actualizada.');

    fixture.detectChanges();
    const status = element.querySelector('[role="status"]');
    expect(status?.textContent ?? '').toContain('Contraseña actualizada.');
  });

  it('blocks the reset password POST when the new password is too short', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openReset(shops[0], shops[0].owners[0]);
    component.resetPasswordForm.setValue({ password: 'short' });
    component.submitReset();

    expect(component.resetPasswordForm.invalid).toBe(true);
    expect(component.resetPasswordForm.controls.password.touched).toBe(true);
    expect(component.resetTarget()).toEqual({ shop: shops[0], owner: shops[0].owners[0] });
    expect(component.resetSaving()).toBe(false);
    httpMock.expectNone(`${environment.apiUrl}/api/v1/admin/shops/1/owners/10/reset-password`);
  });

  it('maps a 404 reset response to the owner not found message', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openReset(shops[0], shops[0].owners[0]);
    component.resetPasswordForm.setValue({ password: 'nueva123' });
    component.submitReset();

    const resetRequest = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/admin/shops/1/owners/10/reset-password`,
    );
    resetRequest.flush({ detail: 'Owner not found' }, { status: 404, statusText: 'Not Found' });

    expect(component.resetSaving()).toBe(false);
    expect(component.resetTarget()).not.toBeNull();
    expect(component.resetError()).toBe('No se encontró el dueño.');
    expect(component.resetSuccess()).toBeNull();

    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent ?? '').toContain(
      'No se encontró el dueño.',
    );
  });

  it('opens only one configuration panel at a time', () => {
    httpMock.expectOne(`${environment.apiUrl}/api/v1/admin/shops`).flush(shops);
    const component = fixture.componentInstance;

    component.openEdit(shops[0]);
    component.openAddOwner(shops[0]);
    expect(component.editPanelOpen()).toBe(false);
    expect(component.addOwnerShop()).toEqual(shops[0]);

    component.openReset(shops[0], shops[0].owners[0]);
    expect(component.addOwnerShop()).toBeNull();
    expect(component.resetTarget()).not.toBeNull();

    component.toggleCreate();
    expect(component.resetTarget()).toBeNull();
    expect(component.panelOpen()).toBe(true);
  });
});
