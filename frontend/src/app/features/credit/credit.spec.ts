import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { Customer } from '../../core/customers/customers.service';
import { CreditMovement } from '../../core/credit/credit.service';
import { ShopContextService } from '../../core/shop/shop-context.service';
import { Credit, buildDebtReminderMessage, buildWhatsAppUrl, formatMovementDate } from './credit';

const CUSTOMERS_URL = `${environment.apiUrl}/api/v1/shops/1/customers`;

describe('Credit', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<Credit>;

  const customers: Customer[] = [
    { id: 7, name: 'Ana Perez', phone: '+51999888777', active: true },
    { id: 8, name: 'Luis Gomez', phone: null, active: false },
    { id: 9, name: 'Rosa Diaz', phone: '987654321', active: true },
  ];

  const balances: Record<number, number> = { 7: 25.5, 8: 0, 9: -10 };

  const movements: CreditMovement[] = [
    {
      id: 2,
      movementType: 'PAYMENT',
      amount: -10,
      paymentMethod: 'YAPE',
      saleId: null,
      note: 'Pago parcial',
      createdAt: '2026-01-02T15:30:00Z',
    },
    {
      id: 1,
      movementType: 'CHARGE',
      amount: 35.5,
      paymentMethod: null,
      saleId: 12,
      note: 'Credit sale 12',
      createdAt: '2026-01-01T10:00:00Z',
    },
  ];

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [Credit],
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

  function createComponent(shopId: number | null = 1): void {
    if (shopId !== null) {
      TestBed.inject(ShopContextService).select(shopId);
    }
    fixture = TestBed.createComponent(Credit);
    fixture.detectChanges();
  }

  function loadMembership(shopId = 1, shopName = 'Bodega de Prueba'): void {
    const shopContext = TestBed.inject(ShopContextService);
    shopContext.select(shopId);
    shopContext.loadShops().subscribe();
    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/me/shops`);
    expect(request.request.method).toBe('GET');
    request.flush([{ shopId, shopName, role: 'OWNER' }]);
  }

  function flushCustomerDebts(
    list: Customer[],
    debtBalances: Record<number, number> = balances,
  ): void {
    for (const customer of list) {
      const request = httpMock.expectOne(
        `${environment.apiUrl}/api/v1/shops/1/customers/${customer.id}/debt`,
      );
      expect(request.request.method).toBe('GET');
      request.flush({ customerId: customer.id, balance: debtBalances[customer.id] ?? 0 });
    }
  }

  function flushCustomerList(
    list: Customer[] = customers,
    debtBalances: Record<number, number> = balances,
  ): void {
    const request = httpMock.expectOne(CUSTOMERS_URL);
    expect(request.request.method).toBe('GET');
    request.flush(list);
    flushCustomerDebts(list, debtBalances);
    fixture.detectChanges();
  }

  function flushCustomersLoad(
    list: Customer[] = customers,
    debtBalances: Record<number, number> = balances,
  ): void {
    flushCustomerList(list, debtBalances);
  }

  function flushDetail(
    customerId: number,
    options: { balance?: number; movements?: CreditMovement[] } = {},
  ): void {
    const debtRequest = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/customers/${customerId}/debt`,
    );
    expect(debtRequest.request.method).toBe('GET');
    debtRequest.flush({ customerId, balance: options.balance ?? 0 });

    const movementsRequest = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/customers/${customerId}/movements`,
    );
    expect(movementsRequest.request.method).toBe('GET');
    movementsRequest.flush(options.movements ?? movements);
    fixture.detectChanges();
  }

  function buttonByText(
    label: string,
    root: ParentNode = element(),
  ): HTMLButtonElement | undefined {
    return Array.from(root.querySelectorAll<HTMLButtonElement>('button')).find(
      (button) => button.textContent?.trim() === label,
    );
  }

  function customerCard(name: string): HTMLElement {
    const card = Array.from(element().querySelectorAll<HTMLElement>('.customer-card')).find(
      (candidate) => candidate.textContent?.includes(name),
    );
    if (card === undefined) {
      throw new Error(`Customer card not found: ${name}`);
    }
    return card;
  }

  function clickCustomerAction(name: string, label: string): void {
    const button = buttonByText(label, customerCard(name));
    if (button === undefined) {
      throw new Error(`Button not found: ${label}`);
    }
    button.click();
    fixture.detectChanges();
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

  function setSelectValue(selector: string, value: string): void {
    const select = element().querySelector<HTMLSelectElement>(selector);
    if (select === null) {
      throw new Error(`Select not found: ${selector}`);
    }
    select.value = value;
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  it('shows a prompt when no shop is selected', () => {
    createComponent(null);

    expect(text()).toContain('Elegí una tienda para empezar.');
  });

  it('loads and renders customers with their debts, phones and inactive status', () => {
    createComponent();
    flushCustomersLoad();

    expect(text()).toContain('Ana Perez');
    expect(text()).toContain('+51999888777');
    expect(text()).toContain('Debe S/ 25.50');
    expect(text()).toContain('Luis Gomez');
    expect(text()).toContain('Sin deuda');
    expect(text()).toContain('Rosa Diaz');
    expect(text()).toContain('Saldo a favor S/ 10.00');
    expect(text()).toContain('Inactivo');
  });

  it('shows loading and the empty state when there are no customers', () => {
    createComponent();

    expect(text()).toContain('Cargando clientes...');

    flushCustomersLoad([]);

    expect(text()).toContain('Todavía no hay clientes.');
    expect(text()).toContain('Usá «Nuevo cliente» para crear el primero.');
  });

  it('shows the API error when loading fails and reloads on retry', () => {
    createComponent();
    httpMock
      .expectOne(CUSTOMERS_URL)
      .flush({ detail: 'Clientes no disponibles' }, { status: 500, statusText: 'Server Error' });
    fixture.detectChanges();

    expect(text()).toContain('Clientes no disponibles');

    buttonByText('Reintentar')!.click();
    fixture.detectChanges();

    flushCustomersLoad();

    expect(text()).toContain('Ana Perez');
  });

  it('creates a customer, closes the panel and reloads customers and debts', () => {
    createComponent();
    flushCustomersLoad([]);

    buttonByText('Nuevo cliente')!.click();
    fixture.detectChanges();
    setInputValue('#customer-name', '  Carla Torres  ');
    setInputValue('#customer-phone', '+51 987 654 321');

    expect(element().querySelector<HTMLInputElement>('#customer-phone')!.value).toBe(
      '+51987654321',
    );

    fixture.componentInstance.submitCustomer();
    fixture.detectChanges();

    const createRequest = httpMock.expectOne(CUSTOMERS_URL);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual({
      name: 'Carla Torres',
      phone: '+51987654321',
    });
    const created: Customer = {
      id: 10,
      name: 'Carla Torres',
      phone: '+51987654321',
      active: true,
    };
    createRequest.flush(created);

    expect(fixture.componentInstance.panelOpen()).toBe(false);
    expect(fixture.componentInstance.saving()).toBe(false);

    flushCustomerList([created], { 10: 0 });

    expect(text()).toContain('Carla Torres');
    expect(text()).toContain('Sin deuda');
  });

  it('creates a customer with a blank phone as null', () => {
    createComponent();
    flushCustomersLoad([]);

    buttonByText('Nuevo cliente')!.click();
    fixture.detectChanges();
    setInputValue('#customer-name', 'Sin Telefono');
    fixture.componentInstance.submitCustomer();

    const createRequest = httpMock.expectOne(CUSTOMERS_URL);
    expect(createRequest.request.method).toBe('POST');
    expect(createRequest.request.body).toEqual({ name: 'Sin Telefono', phone: null });
    createRequest.flush({ id: 11, name: 'Sin Telefono', phone: null, active: true });

    flushCustomerList([{ id: 11, name: 'Sin Telefono', phone: null, active: true }], { 11: 0 });
  });

  it('rejects a blank customer name without calling the API', () => {
    createComponent();
    flushCustomersLoad([]);

    buttonByText('Nuevo cliente')!.click();
    fixture.detectChanges();
    setInputValue('#customer-name', '   ');
    fixture.componentInstance.submitCustomer();
    fixture.detectChanges();

    expect(fixture.componentInstance.panelOpen()).toBe(true);
    expect(fixture.componentInstance.customerForm.controls.name.touched).toBe(true);
    expect(text()).toContain('Ingresá el nombre del cliente.');
    httpMock.expectNone(CUSTOMERS_URL);
  });

  it('rejects an invalid optional phone without calling the API', () => {
    createComponent();
    flushCustomersLoad([]);

    buttonByText('Nuevo cliente')!.click();
    fixture.detectChanges();
    setInputValue('#customer-name', 'Ana');
    setInputValue('#customer-phone', '12345');
    fixture.componentInstance.submitCustomer();
    fixture.detectChanges();

    expect(text()).toContain('Ingresá un teléfono válido: 9 dígitos, o +51 y 9 dígitos.');
    httpMock.expectNone(CUSTOMERS_URL);
  });

  it('maps a generic validation failure when saving a customer', () => {
    createComponent();
    flushCustomersLoad([]);

    buttonByText('Nuevo cliente')!.click();
    fixture.detectChanges();
    setInputValue('#customer-name', 'Ana');
    fixture.componentInstance.submitCustomer();

    const createRequest = httpMock.expectOne(CUSTOMERS_URL);
    createRequest.flush(
      { detail: 'Validation failed' },
      { status: 400, statusText: 'Bad Request' },
    );

    fixture.detectChanges();
    expect(fixture.componentInstance.formError()).toBe('Revisá los datos del cliente.');
    expect(fixture.componentInstance.panelOpen()).toBe(true);
    expect(text()).toContain('Revisá los datos del cliente.');
  });

  it('edits a customer with PUT, sending an empty phone to clear it and the active flag', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Editar');

    expect(element().querySelector<HTMLInputElement>('#customer-name')!.value).toBe('Ana Perez');
    expect(element().querySelector<HTMLInputElement>('#customer-phone')!.value).toBe(
      '+51999888777',
    );
    const activeCheckbox = element().querySelector<HTMLInputElement>('#customer-active')!;
    expect(activeCheckbox.checked).toBe(true);

    setInputValue('#customer-name', 'Ana Perez Actualizada');
    setInputValue('#customer-phone', '');
    activeCheckbox.checked = false;
    activeCheckbox.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    fixture.componentInstance.submitCustomer();
    fixture.detectChanges();

    const updateRequest = httpMock.expectOne(`${CUSTOMERS_URL}/7`);
    expect(updateRequest.request.method).toBe('PUT');
    expect(updateRequest.request.body).toEqual({
      name: 'Ana Perez Actualizada',
      phone: '',
      active: false,
    });
    const updated: Customer = {
      id: 7,
      name: 'Ana Perez Actualizada',
      phone: null,
      active: false,
    };
    updateRequest.flush(updated);

    expect(fixture.componentInstance.panelOpen()).toBe(false);

    flushCustomerList([updated, customers[1], customers[2]]);

    expect(text()).toContain('Ana Perez Actualizada');
    expect(text()).toContain('Inactivo');
  });

  it('selects a customer and renders the debt and movements newest first', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    expect(text()).toContain('Cargando cuenta...');

    flushDetail(7, { balance: 25.5, movements });

    expect(text()).toContain('Deuda: S/ 25.50');
    expect(text()).toContain('Fiado');
    expect(text()).toContain('Pago');
    expect(text()).toContain('+ S/ 35.50');
    expect(text()).toContain('− S/ 10.00');
    expect(text()).toContain('Yape');
    expect(text()).toContain('Pago parcial');
    expect(text()).toContain('Credit sale 12');

    const dates = Array.from(element().querySelectorAll<HTMLTimeElement>('.movement-date')).map(
      (date) => date.textContent?.trim() ?? '',
    );
    expect(dates).toHaveLength(2);
    expect(dates.every((date) => date !== '' && !date.includes('Invalid'))).toBe(true);
  });

  it('renders settled and credit balance labels and the empty movements state', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Luis Gomez', 'Ver cuenta');
    flushDetail(8, { balance: 0, movements: [] });

    expect(text()).toContain('Al día');
    expect(text()).toContain('Sin movimientos.');

    clickCustomerAction('Rosa Diaz', 'Ver cuenta');
    flushDetail(9, { balance: -10, movements: [] });

    expect(text()).toContain('Saldo a favor: S/ 10.00');
  });

  it('registers a payment, shows the hint for overpaying and refreshes debt and movements', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: 25.5, movements });

    setInputValue('#payment-amount', '30');
    expect(text()).toContain('El pago supera la deuda actual.');

    setInputValue('#payment-amount', '10.5');
    expect(text()).not.toContain('El pago supera la deuda actual.');

    setSelectValue('#payment-method', 'YAPE');
    setInputValue('#payment-note', '  abono  ');

    fixture.componentInstance.submitPayment();
    fixture.detectChanges();

    const paymentRequest = httpMock.expectOne(`${CUSTOMERS_URL}/7/payments`);
    expect(paymentRequest.request.method).toBe('POST');
    expect(paymentRequest.request.body).toEqual({
      amount: 10.5,
      paymentMethod: 'YAPE',
      note: 'abono',
    });
    const saved: CreditMovement = {
      id: 3,
      movementType: 'PAYMENT',
      amount: -10.5,
      paymentMethod: 'YAPE',
      saleId: null,
      note: 'abono',
      createdAt: '2026-01-03T12:00:00Z',
    };
    paymentRequest.flush(saved);

    fixture.detectChanges();
    expect(fixture.componentInstance.paymentSuccess()).toBe('Pago registrado: S/ 10.50');
    expect(fixture.componentInstance.paymentForm.controls.amount.value).toBeNull();
    expect(fixture.componentInstance.paymentForm.controls.note.value).toBe('');
    expect(text()).toContain('Pago registrado: S/ 10.50');

    flushDetail(7, { balance: 15, movements: [saved, ...movements] });
    flushCustomerList(customers, { 7: 15, 8: 0, 9: -10 });

    expect(text()).toContain('Pago registrado: S/ 10.50');
    expect(text()).toContain('Deuda: S/ 15.00');
    expect(text()).toContain('Debe S/ 15.00');
    expect(text()).toContain('− S/ 10.50');
    expect(text()).toContain('abono');
  });

  it('rejects a payment over 9 digits and invalid amounts without calling the API', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: 25.5, movements });

    setInputValue('#payment-amount', '1000000000');
    fixture.componentInstance.submitPayment();
    fixture.detectChanges();

    expect(text()).toContain('El monto admite hasta 9 dígitos.');
    httpMock.expectNone(`${CUSTOMERS_URL}/7/payments`);

    setInputValue('#payment-amount', '0');
    fixture.componentInstance.submitPayment();
    fixture.detectChanges();

    expect(text()).toContain('Ingresá un monto mayor a 0.');
    httpMock.expectNone(`${CUSTOMERS_URL}/7/payments`);

    setInputValue('#payment-amount', '1.234');
    fixture.componentInstance.submitPayment();
    fixture.detectChanges();

    expect(text()).toContain('Hasta 2 decimales.');
    httpMock.expectNone(`${CUSTOMERS_URL}/7/payments`);
  });

  it('maps a 404 payment error to a clear message', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: 25.5, movements });

    setInputValue('#payment-amount', '5');
    fixture.componentInstance.submitPayment();

    const paymentRequest = httpMock.expectOne(`${CUSTOMERS_URL}/7/payments`);
    paymentRequest.flush({ detail: 'Not Found' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(fixture.componentInstance.paymentError()).toBe('No se encontró el cliente.');
    expect(text()).toContain('No se encontró el cliente.');
    expect(fixture.componentInstance.paying()).toBe(false);
  });

  it('builds WhatsApp links for a 9-digit phone and a stored +51 phone', () => {
    loadMembership(1, 'Bodega de Prueba');
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Rosa Diaz', 'Ver cuenta');
    flushDetail(9, { balance: 25.5, movements: [] });

    const message = 'Hola Rosa Diaz, te recuerdo tu deuda en Bodega de Prueba: S/ 25.50. ¡Gracias!';
    let link = Array.from(element().querySelectorAll<HTMLAnchorElement>('a')).find(
      (anchor) => anchor.textContent?.trim() === 'Enviar por WhatsApp',
    );
    expect(link).toBeTruthy();
    expect(link?.getAttribute('href')).toBe(
      `https://wa.me/51987654321?text=${encodeURIComponent(message)}`,
    );
    expect(link?.getAttribute('target')).toBe('_blank');
    expect(link?.getAttribute('rel')).toBe('noopener');

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: 25.5, movements: [] });

    link = Array.from(element().querySelectorAll<HTMLAnchorElement>('a')).find(
      (anchor) => anchor.textContent?.trim() === 'Enviar por WhatsApp',
    );
    expect(link).toBeTruthy();
    expect(link?.getAttribute('href')).toBe(
      `https://wa.me/51999888777?text=${encodeURIComponent(
        'Hola Ana Perez, te recuerdo tu deuda en Bodega de Prueba: S/ 25.50. ¡Gracias!',
      )}`,
    );
  });

  it('disables the WhatsApp reminder when the customer has no phone', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Luis Gomez', 'Ver cuenta');
    flushDetail(8, { balance: 20, movements: [] });

    expect(
      Array.from(element().querySelectorAll('a')).some(
        (anchor) => anchor.textContent?.trim() === 'Enviar por WhatsApp',
      ),
    ).toBe(false);
    const whatsappButton = buttonByText('Enviar por WhatsApp');
    expect(whatsappButton).toBeTruthy();
    expect(whatsappButton?.disabled).toBe(true);
    expect(text()).toContain('Agregá un teléfono al cliente para enviar el recordatorio.');
  });

  it('disables the WhatsApp reminder when the balance is not positive', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Rosa Diaz', 'Ver cuenta');
    flushDetail(9, { balance: -5, movements: [] });

    const whatsappButton = buttonByText('Enviar por WhatsApp');
    expect(whatsappButton).toBeTruthy();
    expect(whatsappButton?.disabled).toBe(true);
    expect(text()).toContain('Sin deuda para recordar.');
  });

  it('builds WhatsApp helpers and guards invalid movement dates', () => {
    const message = buildDebtReminderMessage('Ana Perez', 'Bodega de Prueba', 25.5);

    expect(message).toBe(
      'Hola Ana Perez, te recuerdo tu deuda en Bodega de Prueba: S/ 25.50. ¡Gracias!',
    );
    expect(buildWhatsAppUrl('987654321', message)).toBe(
      `https://wa.me/51987654321?text=${encodeURIComponent(message)}`,
    );
    expect(buildWhatsAppUrl('+51 999 888 777', message)).toBe(
      `https://wa.me/51999888777?text=${encodeURIComponent(message)}`,
    );
    expect(formatMovementDate('not-a-date')).toBe('—');
  });

  it('shows a WhatsApp reminder link on the list for debtors with a phone', () => {
    loadMembership(1, 'Bodega de Prueba');
    createComponent();
    flushCustomersLoad();

    const link = Array.from(
      customerCard('Ana Perez').querySelectorAll<HTMLAnchorElement>('a'),
    ).find((anchor) => anchor.textContent?.trim() === 'WhatsApp');
    expect(link).toBeTruthy();
    expect(link?.getAttribute('target')).toBe('_blank');
    expect(link?.getAttribute('rel')).toBe('noopener');
    expect(link?.getAttribute('aria-label')).toBe(
      'Enviar recordatorio por WhatsApp a Ana Perez',
    );
    expect(link?.getAttribute('href')).toBe(
      buildWhatsAppUrl(
        '+51999888777',
        buildDebtReminderMessage('Ana Perez', 'Bodega de Prueba', 25.5),
      ),
    );

    for (const name of ['Luis Gomez', 'Rosa Diaz']) {
      const hasLink = Array.from(customerCard(name).querySelectorAll<HTMLAnchorElement>('a')).some(
        (anchor) => anchor.textContent?.trim() === 'WhatsApp',
      );
      expect(hasLink).toBe(false);
    }
  });

  it('filters the customers list to debtors only', () => {
    createComponent();
    flushCustomersLoad();

    const toggle = element().querySelector<HTMLInputElement>('#debtors-only');
    expect(toggle).not.toBeNull();
    toggle!.checked = true;
    toggle!.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(text()).toContain('Ana Perez');
    expect(text()).not.toContain('Luis Gomez');
    expect(text()).not.toContain('Rosa Diaz');
  });

  it('shows an empty message when no customer has debt while filtering', () => {
    createComponent();
    flushCustomersLoad([customers[1]], { 8: 0 });

    const toggle = element().querySelector<HTMLInputElement>('#debtors-only')!;
    toggle.checked = true;
    toggle.dispatchEvent(new Event('change'));
    fixture.detectChanges();

    expect(text()).toContain('No hay clientes con deuda.');
  });
});
