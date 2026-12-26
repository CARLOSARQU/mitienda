import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import {
  BottleBalance,
  BottleMovement,
  BottleMovementType,
} from '../../core/bottles/bottles.service';
import { Customer } from '../../core/customers/customers.service';
import { ShopContextService } from '../../core/shop/shop-context.service';
import {
  Bottles,
  formatBottleCount,
  formatMovementDate,
  holdingsSummary,
  movementBottlesLabel,
  movementDepositLabel,
  movementSuccessMessage,
  movementTypeLabel,
} from './bottles';

const CUSTOMERS_URL = `${environment.apiUrl}/api/v1/shops/1/customers`;

function balanceUrl(customerId: number): string {
  return `${CUSTOMERS_URL}/${customerId}/bottles`;
}

function movementsUrl(customerId: number): string {
  return `${CUSTOMERS_URL}/${customerId}/bottle-movements`;
}

describe('Bottles', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<Bottles>;

  const customers: Customer[] = [
    { id: 7, name: 'Ana Perez', phone: '+51999888777', active: true },
    { id: 8, name: 'Luis Gomez', phone: null, active: false },
    { id: 9, name: 'Rosa Diaz', phone: '987654321', active: true },
  ];

  const balances: Record<number, BottleBalance> = {
    7: { customerId: 7, bottlesHeld: 3, depositHeld: 15 },
    8: { customerId: 8, bottlesHeld: 0, depositHeld: 0 },
    9: { customerId: 9, bottlesHeld: 1, depositHeld: 0 },
  };

  const movements: BottleMovement[] = [
    {
      id: 2,
      movementType: 'RETURNED',
      bottleQty: -1,
      depositAmount: -5,
      note: 'Devolvió una',
      createdAt: '2026-01-02T15:30:00Z',
    },
    {
      id: 1,
      movementType: 'OUT',
      bottleQty: 3,
      depositAmount: 15,
      note: 'Entrega inicial',
      createdAt: '2026-01-01T10:00:00Z',
    },
  ];

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [Bottles],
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
    fixture = TestBed.createComponent(Bottles);
    fixture.detectChanges();
  }

  function flushCustomerBalances(
    list: Customer[],
    balanceMap: Record<number, BottleBalance> = balances,
  ): void {
    for (const customer of list) {
      const request = httpMock.expectOne(balanceUrl(customer.id));
      expect(request.request.method).toBe('GET');
      request.flush(
        balanceMap[customer.id] ?? { customerId: customer.id, bottlesHeld: 0, depositHeld: 0 },
      );
    }
  }

  function flushCustomersLoad(
    list: Customer[] = customers,
    balanceMap: Record<number, BottleBalance> = balances,
  ): void {
    const request = httpMock.expectOne(CUSTOMERS_URL);
    expect(request.request.method).toBe('GET');
    request.flush(list);
    flushCustomerBalances(list, balanceMap);
    fixture.detectChanges();
  }

  function flushDetail(
    customerId: number,
    options: { balance?: BottleBalance; movements?: BottleMovement[] } = {},
  ): void {
    const balanceRequest = httpMock.expectOne(balanceUrl(customerId));
    expect(balanceRequest.request.method).toBe('GET');
    balanceRequest.flush(
      options.balance ?? balances[customerId] ?? { customerId, bottlesHeld: 0, depositHeld: 0 },
    );

    const movementsRequest = httpMock.expectOne(movementsUrl(customerId));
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

  function setMovementType(type: BottleMovementType): void {
    const radio = element().querySelector<HTMLInputElement>(`input[type="radio"][value="${type}"]`);
    if (radio === null) {
      throw new Error(`Radio not found: ${type}`);
    }
    radio.checked = true;
    radio.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  it('shows a prompt when no shop is selected', () => {
    createComponent(null);

    expect(text()).toContain('Elegí una tienda para empezar.');
  });

  it('shows loading and the empty state when there are no customers', () => {
    createComponent();

    expect(text()).toContain('Cargando clientes...');

    flushCustomersLoad([]);

    expect(text()).toContain('Todavía no hay clientes.');
    expect(text()).toContain('Los clientes se crean en Fiados para registrar botellas.');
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

  it('loads and renders customers with holdings summaries, phones and empty holdings', () => {
    createComponent();
    flushCustomersLoad();

    expect(text()).toContain('Ana Perez');
    expect(text()).toContain('+51999888777');
    expect(text()).toContain('3 botellas · S/ 15.00 en depósito');
    expect(text()).toContain('Luis Gomez');
    expect(text()).toContain('Sin botellas');
    expect(text()).toContain('Rosa Diaz');
    expect(customerCard('Rosa Diaz').textContent).toContain('1 botella');
    expect(customerCard('Rosa Diaz').textContent).not.toContain('1 botellas');
  });

  it('selects a customer and renders the holdings and movements newest first', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    expect(text()).toContain('Cargando cuenta...');

    flushDetail(7, { balance: balances[7], movements });

    expect(text()).toContain('Botellas en poder: 3 botellas');
    expect(text()).toContain('Depósito retenido: S/ 15.00');
    expect(text()).toContain('+3 botellas');
    expect(text()).toContain('−1 botella');
    expect(text()).toContain('+ S/ 15.00');
    expect(text()).toContain('− S/ 5.00');
    expect(text()).toContain('Devolvió una');
    expect(text()).toContain('Entrega inicial');

    const rows = Array.from(element().querySelectorAll<HTMLElement>('.movement-row'));
    expect(rows).toHaveLength(2);
    expect(rows[0].textContent).toContain('Devolución');
    expect(rows[0].textContent).toContain('−1 botella');
    expect(rows[1].textContent).toContain('Entrega');
    expect(rows[1].textContent).toContain('+3 botellas');

    const dates = Array.from(element().querySelectorAll<HTMLTimeElement>('.movement-date')).map(
      (date) => date.textContent?.trim() ?? '',
    );
    expect(dates).toHaveLength(2);
    expect(dates.every((date) => date !== '' && !date.includes('Invalid'))).toBe(true);
  });

  it('renders zero holdings, singular holdings and the empty movements state', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Luis Gomez', 'Ver cuenta');
    flushDetail(8, { balance: balances[8], movements: [] });

    expect(text()).toContain('Botellas en poder: 0 botellas');
    expect(text()).toContain('Depósito retenido: S/ 0.00');
    expect(text()).toContain('No tiene botellas ni depósito con la tienda.');
    expect(text()).toContain('Sin movimientos de botellas.');

    clickCustomerAction('Rosa Diaz', 'Ver cuenta');
    flushDetail(9, { balance: balances[9], movements: [] });

    expect(text()).toContain('Botellas en poder: 1 botella');
    expect(text()).toContain('Depósito retenido: S/ 0.00');
  });

  it('shows the detail error and retries when loading the account fails', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');

    const balanceRequest = httpMock.expectOne(balanceUrl(7));
    const movementsRequest = httpMock.expectOne(movementsUrl(7));
    movementsRequest.flush([]);
    balanceRequest.flush(
      { detail: 'Cuenta no disponible' },
      { status: 500, statusText: 'Server Error' },
    );
    fixture.detectChanges();

    expect(text()).toContain('Cuenta no disponible');

    buttonByText('Reintentar')!.click();
    fixture.detectChanges();

    flushDetail(7, { balance: balances[7], movements });

    expect(text()).toContain('Botellas en poder: 3 botellas');
  });

  it('registers an OUT movement and refreshes the detail and customer balances', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: balances[7], movements });

    expect(buttonByText('Registrar entrega')).toBeTruthy();

    setInputValue('#bottle-qty', '3');
    setInputValue('#bottle-deposit', '15');
    setInputValue('#bottle-note', '  nuevas  ');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();

    const request = httpMock.expectOne(movementsUrl(7));
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      movementType: 'OUT',
      bottleQty: 3,
      depositAmount: 15,
      note: 'nuevas',
    });
    const saved: BottleMovement = {
      id: 3,
      movementType: 'OUT',
      bottleQty: 3,
      depositAmount: 15,
      note: 'nuevas',
      createdAt: '2026-01-03T12:00:00Z',
    };
    request.flush(saved);

    fixture.detectChanges();
    expect(fixture.componentInstance.movementSuccess()).toBe(
      'Entrega registrada: 3 botellas · depósito S/ 15.00',
    );
    expect(fixture.componentInstance.movementForm.controls.bottleQty.value).toBeNull();
    expect(fixture.componentInstance.movementForm.controls.depositAmount.value).toBeNull();
    expect(fixture.componentInstance.movementForm.controls.note.value).toBe('');
    expect(fixture.componentInstance.movementType()).toBe('OUT');
    expect(text()).toContain('Entrega registrada: 3 botellas · depósito S/ 15.00');

    flushDetail(7, {
      balance: { customerId: 7, bottlesHeld: 6, depositHeld: 30 },
      movements: [saved, ...movements],
    });
    flushCustomersLoad(customers, {
      7: { customerId: 7, bottlesHeld: 6, depositHeld: 30 },
      8: balances[8],
      9: balances[9],
    });

    expect(text()).toContain('Botellas en poder: 6 botellas');
    expect(text()).toContain('Depósito retenido: S/ 30.00');
    expect(text()).toContain('6 botellas · S/ 30.00 en depósito');
    expect(text()).toContain('nuevas');
  });

  it('registers a RETURNED movement with positive magnitudes and resets the form', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: balances[7], movements });

    setMovementType('RETURNED');
    expect(buttonByText('Registrar devolución')).toBeTruthy();

    setInputValue('#bottle-qty', '1');
    setInputValue('#bottle-deposit', '5');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();

    const request = httpMock.expectOne(movementsUrl(7));
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      movementType: 'RETURNED',
      bottleQty: 1,
      depositAmount: 5,
    });
    const saved: BottleMovement = {
      id: 3,
      movementType: 'RETURNED',
      bottleQty: -1,
      depositAmount: -5,
      note: null,
      createdAt: '2026-01-03T12:00:00Z',
    };
    request.flush(saved);
    fixture.detectChanges();

    expect(text()).toContain('Devolución registrada: 1 botella · depósito S/ 5.00');
    expect(fixture.componentInstance.movementType()).toBe('OUT');
    expect(fixture.componentInstance.movementForm.controls.bottleQty.value).toBeNull();
    expect(fixture.componentInstance.movementForm.controls.depositAmount.value).toBeNull();
    expect(buttonByText('Registrar entrega')).toBeTruthy();

    flushDetail(7, {
      balance: { customerId: 7, bottlesHeld: 2, depositHeld: 10 },
      movements: [saved, ...movements],
    });
    flushCustomersLoad(customers, {
      7: { customerId: 7, bottlesHeld: 2, depositHeld: 10 },
      8: balances[8],
      9: balances[9],
    });
  });

  it('rejects a blank, zero, fractional or oversized quantity without calling the API', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: balances[7], movements });

    setInputValue('#bottle-qty', '');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();
    expect(text()).toContain('Ingresá una cantidad.');
    httpMock.expectNone(movementsUrl(7));

    setInputValue('#bottle-qty', '0');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();
    expect(text()).toContain('La cantidad debe ser un número entero mayor o igual a 1.');
    httpMock.expectNone(movementsUrl(7));

    setInputValue('#bottle-qty', '1.5');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();
    expect(text()).toContain('La cantidad debe ser un número entero mayor o igual a 1.');
    httpMock.expectNone(movementsUrl(7));

    setInputValue('#bottle-qty', '1000000000');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();
    expect(text()).toContain('El monto admite hasta 9 dígitos.');
    httpMock.expectNone(movementsUrl(7));
  });

  it('rejects deposits over 9 digits, negative or with more than 2 decimals without calling the API', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: balances[7], movements });

    setInputValue('#bottle-qty', '1');
    setInputValue('#bottle-deposit', '1000000000');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();
    expect(text()).toContain('El monto admite hasta 9 dígitos.');
    httpMock.expectNone(movementsUrl(7));

    setInputValue('#bottle-deposit', '1.234');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();
    expect(text()).toContain('Hasta 2 decimales.');
    httpMock.expectNone(movementsUrl(7));

    setInputValue('#bottle-deposit', '-1');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();
    expect(text()).toContain('Ingresá un monto mayor o igual a 0.');
    httpMock.expectNone(movementsUrl(7));
  });

  it('maps a 404 movement error to a clear message', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: balances[7], movements });

    setInputValue('#bottle-qty', '1');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();

    const request = httpMock.expectOne(movementsUrl(7));
    request.flush({ detail: 'Not Found' }, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(fixture.componentInstance.movementError()).toBe('No se encontró el cliente.');
    expect(text()).toContain('No se encontró el cliente.');
    expect(fixture.componentInstance.registering()).toBe(false);
  });

  it('shows the API validation detail when the server rejects a movement', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    flushDetail(7, { balance: balances[7], movements });

    setInputValue('#bottle-qty', '1');
    fixture.componentInstance.submitMovement();
    fixture.detectChanges();

    const request = httpMock.expectOne(movementsUrl(7));
    request.flush(
      { detail: 'Bottle quantity must be at least 1' },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();

    expect(text()).toContain('Bottle quantity must be at least 1');
    expect(fixture.componentInstance.registering()).toBe(false);
  });

  it('shows the over-return hint only for RETURNED movements exceeding holdings', () => {
    createComponent();
    flushCustomersLoad();

    clickCustomerAction('Ana Perez', 'Ver cuenta');
    expect(fixture.componentInstance.exceedsHoldings()).toBe(false);

    flushDetail(7, { balance: balances[7], movements });

    setInputValue('#bottle-qty', '10');
    expect(text()).not.toContain('Estás devolviendo más de lo registrado.');

    setMovementType('RETURNED');
    setInputValue('#bottle-qty', '3');
    setInputValue('#bottle-deposit', '15');
    expect(text()).not.toContain('Estás devolviendo más de lo registrado.');

    setInputValue('#bottle-qty', '4');
    expect(text()).toContain('Estás devolviendo más de lo registrado.');

    setInputValue('#bottle-qty', '3');
    setInputValue('#bottle-deposit', '16');
    expect(text()).toContain('Estás devolviendo más de lo registrado.');

    setInputValue('#bottle-deposit', '10');
    expect(text()).not.toContain('Estás devolviendo más de lo registrado.');
  });

  it('formats bottle helpers and guards invalid movement dates', () => {
    expect(formatBottleCount(0)).toBe('0 botellas');
    expect(formatBottleCount(1)).toBe('1 botella');
    expect(formatBottleCount(3)).toBe('3 botellas');
    expect(holdingsSummary({ bottlesHeld: 0, depositHeld: 0 })).toBe('Sin botellas');
    expect(holdingsSummary({ bottlesHeld: 1, depositHeld: 0 })).toBe('1 botella');
    expect(holdingsSummary({ bottlesHeld: 2, depositHeld: 8.5 })).toBe(
      '2 botellas · S/ 8.50 en depósito',
    );
    expect(movementTypeLabel('OUT')).toBe('Entrega');
    expect(movementTypeLabel('RETURNED')).toBe('Devolución');
    expect(movementBottlesLabel({ movementType: 'OUT', bottleQty: 3 })).toBe('+3 botellas');
    expect(movementBottlesLabel({ movementType: 'RETURNED', bottleQty: -1 })).toBe('−1 botella');
    expect(movementDepositLabel({ movementType: 'OUT', depositAmount: 15 })).toBe('+ S/ 15.00');
    expect(movementDepositLabel({ movementType: 'OUT', depositAmount: 0 })).toBe('');
    expect(movementDepositLabel({ movementType: 'RETURNED', depositAmount: -5 })).toBe('− S/ 5.00');
    expect(movementSuccessMessage('OUT', 3, 15)).toBe(
      'Entrega registrada: 3 botellas · depósito S/ 15.00',
    );
    expect(movementSuccessMessage('RETURNED', 1, 0)).toBe('Devolución registrada: 1 botella');
    expect(formatMovementDate('not-a-date')).toBe('—');
  });
});
