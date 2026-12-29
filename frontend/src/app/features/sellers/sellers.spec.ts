import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { Seller } from '../../core/sellers/sellers.service';
import { ShopContextService } from '../../core/shop/shop-context.service';
import { Sellers } from './sellers';

const SELLERS_URL = `${environment.apiUrl}/api/v1/shops/1/sellers`;

describe('Sellers', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<Sellers>;

  const sellers: Seller[] = [
    {
      id: 5,
      phone: '+51999888777',
      fullName: 'Ana Vendedora',
      email: 'ana@example.com',
      active: true,
    },
    { id: 6, phone: '+51999888888', fullName: 'Luis Vendedor', email: null, active: false },
  ];

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [Sellers],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  function element(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  function text(): string {
    return element().textContent ?? '';
  }

  function loadMembership(
    shopId = 1,
    shopName = 'Bodega de Prueba',
    role: 'OWNER' | 'SELLER' = 'OWNER',
  ): void {
    const shopContext = TestBed.inject(ShopContextService);
    shopContext.select(shopId);
    shopContext.loadShops().subscribe();
    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/me/shops`);
    expect(request.request.method).toBe('GET');
    request.flush([{ shopId, shopName, role }]);
  }

  function createComponent(shopId: number | null = 1): void {
    if (shopId !== null) {
      TestBed.inject(ShopContextService).select(shopId);
    }
    fixture = TestBed.createComponent(Sellers);
    fixture.detectChanges();
  }

  function flushList(list: Seller[] = sellers): void {
    const request = httpMock.expectOne(SELLERS_URL);
    expect(request.request.method).toBe('GET');
    request.flush(list);
    fixture.detectChanges();
  }

  function buttonByText(label: string): HTMLButtonElement | undefined {
    return Array.from(element().querySelectorAll<HTMLButtonElement>('button')).find(
      (button) => button.textContent?.trim() === label,
    );
  }

  function setInputValue(selector: string, value: string): void {
    const input = element().querySelector<HTMLInputElement>(selector);
    if (input === null) {
      throw new Error(`Input not found: ${selector}`);
    }
    input.value = value;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  it('shows a prompt when no shop is selected', () => {
    createComponent(null);

    expect(text()).toContain('Elegí una tienda para empezar.');
  });

  it('shows a loading placeholder until the membership is resolved', () => {
    createComponent();

    expect(text()).toContain('Cargando...');
    expect(text()).not.toContain('Solo el dueño puede gestionar vendedores.');
    httpMock.expectNone(SELLERS_URL);
  });

  it('shows the owner-only message for sellers without calling the API', () => {
    loadMembership(1, 'Bodega de Prueba', 'SELLER');
    createComponent();

    expect(text()).toContain('Solo el dueño puede gestionar vendedores.');
    httpMock.expectNone(SELLERS_URL);
  });

  it('loads and renders the sellers of the shop', () => {
    loadMembership();
    createComponent();
    flushList();

    expect(text()).toContain('Ana Vendedora');
    expect(text()).toContain('+51999888777');
    expect(text()).toContain('ana@example.com');
    expect(text()).toContain('Luis Vendedor');
    expect(text()).toContain('Inactivo');
  });

  it('shows the empty state when there are no sellers', () => {
    loadMembership();
    createComponent();
    flushList([]);

    expect(text()).toContain('Todavía no hay vendedores.');
    expect(text()).toContain('Usá «Nuevo vendedor» para crear el primero.');
  });

  it('creates a seller and reloads the list', () => {
    loadMembership();
    createComponent();
    flushList([]);

    buttonByText('Nuevo vendedor')!.click();
    fixture.detectChanges();

    setInputValue('#seller-phone', '987654321');
    setInputValue('#seller-name', '  Luis Vendedor  ');
    setInputValue('#seller-email', ' luis@example.com ');
    setInputValue('#seller-password', 'secret123');

    buttonByText('Crear vendedor')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(SELLERS_URL);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      phone: '987654321',
      fullName: 'Luis Vendedor',
      email: 'luis@example.com',
      password: 'secret123',
    });
    request.flush({
      id: 9,
      phone: '+51987654321',
      fullName: 'Luis Vendedor',
      email: 'luis@example.com',
      active: true,
    });
    fixture.detectChanges();

    expect(element().querySelector('#seller-phone')).toBeNull();
    flushList(sellers);
    expect(text()).toContain('Ana Vendedora');
  });

  it('sends a null email when the email is blank', () => {
    loadMembership();
    createComponent();
    flushList([]);

    buttonByText('Nuevo vendedor')!.click();
    fixture.detectChanges();

    setInputValue('#seller-phone', '987654321');
    setInputValue('#seller-name', 'Sin Correo');
    setInputValue('#seller-password', 'secret123');

    buttonByText('Crear vendedor')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(SELLERS_URL);
    expect(request.request.body).toEqual({
      phone: '987654321',
      fullName: 'Sin Correo',
      email: null,
      password: 'secret123',
    });
    request.flush({
      id: 9,
      phone: '+51987654321',
      fullName: 'Sin Correo',
      email: null,
      active: true,
    });
    flushList([]);
  });

  it('blocks an invalid seller form without calling the API', () => {
    loadMembership();
    createComponent();
    flushList([]);

    buttonByText('Nuevo vendedor')!.click();
    fixture.detectChanges();

    buttonByText('Crear vendedor')!.click();
    fixture.detectChanges();

    expect(text()).toContain('Ingresá el teléfono del vendedor.');
    expect(text()).toContain('Ingresá el nombre del vendedor.');
    expect(text()).toContain('Ingresá una contraseña.');
    httpMock.expectNone(SELLERS_URL);

    setInputValue('#seller-phone', '123');
    setInputValue('#seller-name', 'X');
    setInputValue('#seller-email', 'no-es-email');
    setInputValue('#seller-password', '1234567');

    buttonByText('Crear vendedor')!.click();
    fixture.detectChanges();

    expect(text()).toContain('Ingresá un teléfono válido: 9 dígitos, o +51 y 9 dígitos.');
    expect(text()).toContain('Ingresá un email válido.');
    expect(text()).toContain('La contraseña debe tener al menos 8 caracteres.');
    httpMock.expectNone(SELLERS_URL);
  });

  it('shows the API error detail when creating fails and keeps the panel open', () => {
    loadMembership();
    createComponent();
    flushList([]);

    buttonByText('Nuevo vendedor')!.click();
    fixture.detectChanges();
    setInputValue('#seller-phone', '987654321');
    setInputValue('#seller-name', 'Luis');
    setInputValue('#seller-password', 'secret123');

    buttonByText('Crear vendedor')!.click();
    fixture.detectChanges();

    httpMock
      .expectOne(SELLERS_URL)
      .flush(
        { detail: 'A user with this phone already exists' },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();

    expect(text()).toContain('A user with this phone already exists');
    expect(element().querySelector('#seller-phone')).not.toBeNull();
  });

  it('resets a seller password and shows the success banner', () => {
    loadMembership();
    createComponent();
    flushList();

    buttonByText('Cambiar contraseña')!.click();
    fixture.detectChanges();

    setInputValue('#seller-reset-password', 'nuevaPass1');
    buttonByText('Guardar contraseña')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(`${SELLERS_URL}/5/reset-password`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ password: 'nuevaPass1' });
    request.flush(null, { status: 204, statusText: 'No Content' });
    fixture.detectChanges();

    expect(text()).toContain('Contraseña actualizada.');
    expect(element().querySelector('#seller-reset-password')).toBeNull();
  });

  it('blocks a short reset password and maps 404 to a friendly message', () => {
    loadMembership();
    createComponent();
    flushList();

    buttonByText('Cambiar contraseña')!.click();
    fixture.detectChanges();

    setInputValue('#seller-reset-password', '1234567');
    buttonByText('Guardar contraseña')!.click();
    fixture.detectChanges();

    expect(text()).toContain('La contraseña debe tener al menos 8 caracteres.');
    httpMock.expectNone(`${SELLERS_URL}/5/reset-password`);

    setInputValue('#seller-reset-password', 'nuevaPass1');
    buttonByText('Guardar contraseña')!.click();
    fixture.detectChanges();

    httpMock
      .expectOne(`${SELLERS_URL}/5/reset-password`)
      .flush({ detail: 'Seller not found' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(text()).toContain('No se encontró el vendedor.');
    expect(element().querySelector('#seller-reset-password')).not.toBeNull();
  });

  it('shows a load error and retries', () => {
    loadMembership();
    createComponent();

    httpMock
      .expectOne(SELLERS_URL)
      .flush(
        { detail: 'Vendedores no disponibles' },
        { status: 500, statusText: 'Server Error' },
      );
    fixture.detectChanges();

    expect(text()).toContain('Vendedores no disponibles');

    buttonByText('Reintentar')!.click();
    fixture.detectChanges();

    flushList();
    expect(text()).toContain('Ana Vendedora');
  });
});
