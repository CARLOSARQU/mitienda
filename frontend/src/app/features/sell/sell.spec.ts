import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { environment } from '../../../environments/environment';
import { Product } from '../../core/catalog/catalog.service';
import { Customer } from '../../core/customers/customers.service';
import { CashSession, Sale } from '../../core/sales/sales.service';
import { Shop, ShopContextService } from '../../core/shop/shop-context.service';
import { BarcodeScanner } from '../../shared/barcode-scanner/barcode-scanner';
import { Sell } from './sell';

describe('Sell', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<Sell>;

  const shopWithDrawer: Shop = {
    id: 1,
    name: 'Bodega de Prueba',
    address: 'Av. Siempre Viva 123',
    phone: '999888777',
    active: true,
    usesCashDrawer: true,
  };

  const shopWithoutDrawer: Shop = {
    ...shopWithDrawer,
    usesCashDrawer: false,
  };

  const openSession: CashSession = {
    id: 3,
    openingAmount: 100,
    openedAt: '2026-01-01T08:00:00Z',
    expectedAmount: 100,
    countedAmount: null,
    difference: null,
    closedAt: null,
  };

  const products: Product[] = [
    {
      id: 1,
      name: 'Coca Cola',
      category: null,
      barcode: '7501055300075',
      unit: 'UNIT',
      salePrice: 3.5,
      costPrice: 2,
      active: true,
    },
    {
      id: 2,
      name: 'Arroz',
      category: null,
      barcode: '7501000000001',
      unit: 'UNIT',
      salePrice: 4.5,
      costPrice: 3,
      active: true,
    },
    {
      id: 3,
      name: 'Galleta archivada',
      category: null,
      barcode: '7501000000002',
      unit: 'UNIT',
      salePrice: 2,
      costPrice: 1,
      active: false,
    },
  ];

  const kgProduct: Product = {
    id: 4,
    name: 'Papa',
    category: null,
    barcode: '7501000000003',
    unit: 'KG',
    salePrice: 4.5,
    costPrice: 2.5,
    active: true,
  };

  const customers: Customer[] = [
    { id: 7, name: 'Ana Perez', phone: '+51999888777', active: true },
    { id: 8, name: 'Luis Gomez', phone: null, active: false },
  ];

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [Sell],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  function createComponent(shopId: number | null = 1): void {
    if (shopId !== null) {
      TestBed.inject(ShopContextService).select(shopId);
    }
    fixture = TestBed.createComponent(Sell);
    fixture.detectChanges();
  }

  interface LoadOptions {
    shop?: Shop;
    products?: Product[];
    session?: CashSession | null;
    customers?: Customer[];
  }

  function flushShopLoad(options: LoadOptions = {}): void {
    const shop = options.shop ?? shopWithDrawer;
    const shopProducts = options.products ?? products;
    const session = options.session === undefined ? openSession : options.session;
    const shopCustomers = options.customers ?? customers;

    const shopRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1`);
    expect(shopRequest.request.method).toBe('GET');
    shopRequest.flush(shop);

    const productsRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/products`);
    expect(productsRequest.request.method).toBe('GET');
    productsRequest.flush(shopProducts);

    if (shop.usesCashDrawer) {
      const sessionRequest = httpMock.expectOne(
        `${environment.apiUrl}/api/v1/shops/1/cash-sessions/current`,
      );
      expect(sessionRequest.request.method).toBe('GET');
      if (session === null) {
        sessionRequest.flush(null, { status: 204, statusText: 'No Content' });
      } else {
        sessionRequest.flush(session);
      }
    }

    const customersRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/customers`);
    expect(customersRequest.request.method).toBe('GET');
    customersRequest.flush(shopCustomers);

    fixture.detectChanges();
  }

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  function buttonByText(label: string): HTMLButtonElement | undefined {
    return Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button'),
    ).find((button) => button.textContent?.trim() === label);
  }

  function productButton(name: string): HTMLButtonElement {
    const buttons = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('.product-option'),
    );
    const match = buttons.find((button) => button.textContent?.includes(name));
    if (match === undefined) {
      throw new Error(`Product button not found: ${name}`);
    }
    return match;
  }

  function setInputValue(selector: string, value: string): void {
    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(selector);
    if (input === null) {
      throw new Error(`Input not found: ${selector}`);
    }
    input.value = value;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  function setSelectValue(selector: string, value: string): void {
    const select = (fixture.nativeElement as HTMLElement).querySelector<HTMLSelectElement>(
      selector,
    );
    if (select === null) {
      throw new Error(`Select not found: ${selector}`);
    }
    select.value = value;
    select.dispatchEvent(new Event('change'));
    fixture.detectChanges();
  }

  function openCloseCashDetails(): void {
    const details = (fixture.nativeElement as HTMLElement).querySelector<HTMLDetailsElement>(
      '.cash-close-details',
    );
    if (details === null) {
      throw new Error('Close cash details not found');
    }
    details.open = true;
    fixture.detectChanges();
  }

  it('shows a prompt when no shop is selected', () => {
    createComponent(null);

    expect(text()).toContain('Elegí una tienda para empezar.');
  });

  it('loads and renders active products, shop details and the current cash session', () => {
    createComponent();
    flushShopLoad();

    expect(text()).toContain('Coca Cola');
    expect(text()).toContain('S/ 3.50');
    expect(text()).toContain('Arroz');
    expect(text()).not.toContain('Galleta archivada');
    expect(text()).toContain('Caja abierta');
    expect(text()).toContain('Monto de apertura: S/ 100.00');
  });

  it('hides the cash drawer panel when the shop does not use a cash drawer', () => {
    createComponent();
    flushShopLoad({ shop: shopWithoutDrawer, session: null });

    expect(text()).not.toContain('Caja abierta');
    expect(text()).not.toContain('Caja cerrada');
    expect((fixture.nativeElement as HTMLElement).querySelector('.cash-panel')).toBeNull();
  });

  it('shows the empty product state when there are no active products', () => {
    createComponent();
    flushShopLoad({ products: [products[2]] });

    expect(text()).toContain('No hay productos activos en esta tienda.');
  });

  it('filters the product picker by name', () => {
    createComponent();
    flushShopLoad();

    setInputValue('#sell-product-search', 'arroz');

    const options = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('.product-option'),
    );
    expect(options).toHaveLength(1);
    expect(options[0].textContent).toContain('Arroz');
  });

  it('adds a product to the cart on click and updates the total', () => {
    createComponent();
    flushShopLoad();

    productButton('Coca Cola').click();
    fixture.detectChanges();

    expect(text()).toContain('Subtotal: S/ 3.50');
    expect(text()).toContain('Total: S/ 3.50');

    productButton('Arroz').click();
    fixture.detectChanges();

    expect(text()).toContain('Total: S/ 8.00');

    productButton('Coca Cola').click();
    fixture.detectChanges();

    expect(text()).toContain('Total: S/ 11.50');
  });

  it('adjusts quantities with the buttons and number input and removes items', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    element.querySelector<HTMLButtonElement>('button[aria-label="Sumar unidad"]')!.click();
    fixture.detectChanges();
    expect(text()).toContain('Total: S/ 7.00');

    setInputValue('.quantity-input', '2.5');
    expect(text()).toContain('Subtotal: S/ 8.75');
    expect(text()).toContain('Total: S/ 8.75');

    element.querySelector<HTMLButtonElement>('button[aria-label="Restar unidad"]')!.click();
    fixture.detectChanges();
    expect(text()).toContain('Total: S/ 5.25');

    buttonByText('Quitar')!.click();
    fixture.detectChanges();
    expect(text()).toContain('Agregá productos al carrito.');
  });

  it('renders the kg unit suffix and steps by 0.1 for weighed products', () => {
    createComponent();
    flushShopLoad({ products: [kgProduct] });

    const option = productButton('Papa');
    expect(option.textContent).toContain('S/ 4.50 / kg');

    option.click();
    fixture.detectChanges();

    expect(text()).toContain('Precio unitario: S/ 4.50 / kg');
    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '.quantity-input',
    );
    expect(input?.min).toBe('0.001');
    expect(input?.getAttribute('aria-label')).toContain('kg');

    const element = fixture.nativeElement as HTMLElement;
    element.querySelector<HTMLButtonElement>('button[aria-label="Restar unidad"]')!.click();
    fixture.detectChanges();
    expect(text()).toContain('Subtotal: S/ 4.05');
    expect(text()).toContain('Total: S/ 4.05');

    element.querySelector<HTMLButtonElement>('button[aria-label="Sumar unidad"]')!.click();
    fixture.detectChanges();
    expect(text()).toContain('Total: S/ 4.50');

    setInputValue('.quantity-input', '0.2');
    expect(text()).toContain('Total: S/ 0.90');

    element.querySelector<HTMLButtonElement>('button[aria-label="Sumar unidad"]')!.click();
    fixture.detectChanges();
    expect(text()).toContain('Total: S/ 1.35');

    setInputValue('.quantity-input', '0.05');
    element.querySelector<HTMLButtonElement>('button[aria-label="Restar unidad"]')!.click();
    fixture.detectChanges();
    expect(text()).toContain('Total: S/ 0.45');
  });

  it('blocks submitting when a cart quantity is invalid', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    setInputValue('.quantity-input', '0');

    expect(text()).toContain('Revisá las cantidades del carrito: deben ser mayores a 0.');
    expect(buttonByText('Registrar venta')!.disabled).toBe(true);

    fixture.componentInstance.submitSale();
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(fixture.componentInstance.saleError()).toBe(
      'Revisá las cantidades del carrito: deben ser mayores a 0.',
    );
  });

  it('adds a product when scanning a matching barcode and hints on unknown codes', () => {
    createComponent();
    flushShopLoad();

    buttonByText('Escanear')!.click();
    fixture.detectChanges();
    expect(fixture.componentInstance.scannerOpen()).toBe(true);

    const scanner = fixture.debugElement.query(By.directive(BarcodeScanner))
      .componentInstance as BarcodeScanner;
    scanner.detected.emit(' 7501055300075 ');
    fixture.detectChanges();

    expect(fixture.componentInstance.scannerOpen()).toBe(false);
    expect(text()).toContain('Total: S/ 3.50');
    expect(
      (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('#sell-barcode')
        ?.value,
    ).toBe('');

    setInputValue('#sell-barcode', '9999999999999');
    const barcodeInput = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '#sell-barcode',
    )!;
    const event = new KeyboardEvent('keydown', { key: 'Enter', cancelable: true });
    barcodeInput.dispatchEvent(event);
    fixture.detectChanges();

    expect(event.defaultPrevented).toBe(true);
    expect(text()).toContain('No hay un producto con ese código en esta tienda.');
  });

  it('submits a cash sale, clears the cart and refreshes the cash session', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    const submit = buttonByText('Registrar venta')!;
    expect(submit.disabled).toBe(false);
    submit.click();
    fixture.detectChanges();

    const saleRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(saleRequest.request.method).toBe('POST');
    expect(saleRequest.request.body).toEqual({
      paymentType: 'CASH',
      paymentMethod: 'CASH',
      items: [{ productId: 1, quantity: 2 }],
    });
    expect('customerId' in saleRequest.request.body).toBe(false);

    const sale: Sale = {
      id: 42,
      total: 7,
      paymentType: 'CASH',
      paymentMethod: 'CASH',
      cashSessionId: 3,
      createdAt: '2026-01-01T10:00:00Z',
      items: [
        {
          productId: 1,
          productName: 'Coca Cola',
          unitPrice: 3.5,
          quantity: 2,
          subtotal: 7,
        },
      ],
    };
    saleRequest.flush(sale);
    fixture.detectChanges();

    const sessionRequest = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/cash-sessions/current`,
    );
    expect(sessionRequest.request.method).toBe('GET');
    sessionRequest.flush({ ...openSession, expectedAmount: 107 });
    fixture.detectChanges();

    expect(fixture.componentInstance.cart()).toEqual([]);
    expect(text()).toContain('Venta registrada: S/ 7.00');
    expect(text()).toContain('venta #42');
    expect(text()).toContain('Agregá productos al carrito.');
  });

  it('sends the selected payment method for a cash sale', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    setSelectValue('#payment-method', 'YAPE');
    buttonByText('Registrar venta')!.click();
    fixture.detectChanges();

    const saleRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(saleRequest.request.body).toEqual({
      paymentType: 'CASH',
      paymentMethod: 'YAPE',
      items: [{ productId: 1, quantity: 1 }],
    });
    saleRequest.flush({
      id: 44,
      total: 3.5,
      paymentType: 'CASH',
      paymentMethod: 'YAPE',
      cashSessionId: 3,
      createdAt: '2026-01-01T10:05:00Z',
      items: [],
    } satisfies Sale);
    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/shops/1/cash-sessions/current`)
      .flush(openSession);
  });

  it('blocks a credit sale until a customer is selected and sends customerId without paymentMethod', () => {
    createComponent();
    flushShopLoad({ shop: shopWithoutDrawer, session: null });
    productButton('Coca Cola').click();
    fixture.detectChanges();

    fixture.componentInstance.setPaymentType('CREDIT');
    fixture.detectChanges();

    expect(text()).toContain('Ana Perez');
    expect(text()).not.toContain('Luis Gomez');
    const submit = buttonByText('Registrar venta')!;
    expect(submit.disabled).toBe(true);

    fixture.componentInstance.submitSale();
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(fixture.componentInstance.saleError()).toBe('Elegí un cliente para vender al fiado.');

    setSelectValue('#credit-customer', '7');
    expect(buttonByText('Registrar venta')!.disabled).toBe(false);

    buttonByText('Registrar venta')!.click();
    fixture.detectChanges();

    const saleRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(saleRequest.request.method).toBe('POST');
    expect(saleRequest.request.body).toEqual({
      paymentType: 'CREDIT',
      customerId: 7,
      items: [{ productId: 1, quantity: 1 }],
    });
    expect('paymentMethod' in saleRequest.request.body).toBe(false);

    saleRequest.flush({
      id: 43,
      total: 3.5,
      paymentType: 'CREDIT',
      paymentMethod: null,
      cashSessionId: null,
      createdAt: '2026-01-01T10:10:00Z',
      items: [],
    } satisfies Sale);
    fixture.detectChanges();

    expect(text()).toContain('Venta registrada: S/ 3.50');
  });

  it('shows a hint when there are no active customers for credit sales', () => {
    createComponent();
    flushShopLoad({
      shop: shopWithoutDrawer,
      session: null,
      customers: [{ id: 9, name: 'Cliente inactivo', phone: null, active: false }],
    });

    fixture.componentInstance.setPaymentType('CREDIT');
    fixture.detectChanges();

    expect(text()).toContain('No hay clientes activos registrados.');
    expect((fixture.nativeElement as HTMLElement).querySelector('#credit-customer')).toBeNull();
  });

  it('blocks a cash sale while the cash drawer is closed', () => {
    createComponent();
    flushShopLoad({ session: null });
    productButton('Coca Cola').click();
    fixture.detectChanges();

    expect(text()).toContain('Caja cerrada');
    expect(text()).toContain('Abrí la caja para vender al contado.');
    expect(buttonByText('Registrar venta')!.disabled).toBe(true);

    fixture.componentInstance.submitSale();
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(fixture.componentInstance.saleError()).toBe('Abrí la caja para vender al contado.');
  });

  it('opens the cash session with the opening amount and updates the state', () => {
    createComponent();
    flushShopLoad({ session: null });

    setInputValue('#opening-amount', '100');
    buttonByText('Abrir caja')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/cash-sessions`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ openingAmount: 100 });
    request.flush(openSession);
    fixture.detectChanges();

    expect(text()).toContain('Caja abierta');
    expect(text()).toContain('Monto de apertura: S/ 100.00');
    expect(text()).not.toContain('Caja cerrada');
  });

  it('keeps the close cash form collapsed while the session is open', () => {
    createComponent();
    flushShopLoad();

    const details = (fixture.nativeElement as HTMLElement).querySelector<HTMLDetailsElement>(
      '.cash-close-details',
    );
    expect(details).not.toBeNull();
    expect(details?.open).toBe(false);
    expect(buttonByText('Cerrar caja')).toBeUndefined();
    expect(buttonByText('Confirmar cierre')).toBeTruthy();

    const summary = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>(
      '.cash-close-summary',
    );
    expect(summary?.textContent?.trim()).toBe('Cerrar caja');
  });

  it('closes the cash session with the counted amount and shows the difference', () => {
    createComponent();
    flushShopLoad();

    openCloseCashDetails();
    setInputValue('#counted-amount', '90');
    buttonByText('Confirmar cierre')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/cash-sessions/3/close`,
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ countedAmount: 90 });
    request.flush({
      ...openSession,
      expectedAmount: 120,
      countedAmount: 90,
      difference: -30,
      closedAt: '2026-01-01T20:00:00Z',
    });
    fixture.detectChanges();

    expect(fixture.componentInstance.cashSession()).toBeNull();
    expect(text()).toContain('Caja cerrada');
    expect(text()).toContain('Monto esperado: S/ 120.00');
    expect(text()).toContain('Monto contado: S/ 90.00');
    expect(text()).toContain('Diferencia: S/ -30.00');
  });

  it('maps a 409 when opening the cash session to a friendly message', () => {
    createComponent();
    flushShopLoad({ session: null });

    setInputValue('#opening-amount', '50');
    buttonByText('Abrir caja')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/cash-sessions`);
    request.flush(null, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();

    expect(text()).toContain('Ya hay una caja abierta.');
  });

  it('maps a 409 when closing the cash session to a friendly message', () => {
    createComponent();
    flushShopLoad();

    setInputValue('#counted-amount', '50');
    openCloseCashDetails();
    buttonByText('Confirmar cierre')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(
      `${environment.apiUrl}/api/v1/shops/1/cash-sessions/3/close`,
    );
    request.flush(null, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();

    expect(text()).toContain('La caja ya fue cerrada.');
  });

  it('maps a 409 on a cash sale to a friendly message and keeps the cart', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    buttonByText('Registrar venta')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sales`);
    request.flush(null, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();

    expect(text()).toContain('No hay una caja abierta.');
    expect(fixture.componentInstance.cart()).toHaveLength(1);
  });

  it('shows the API error detail when a sale fails and keeps the cart', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    buttonByText('Registrar venta')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sales`);
    request.flush({ detail: 'Product is not active' }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();

    expect(text()).toContain('Product is not active');
    expect(fixture.componentInstance.cart()).toHaveLength(1);
  });

  it('shows a message and blocks submit when a cart quantity has more than 9 integer digits', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '.quantity-input',
    );
    expect(input?.max).toBe('999999999');

    setInputValue('.quantity-input', '1000000000');

    expect(text()).toContain('La cantidad admite hasta 9 dígitos.');
    expect(buttonByText('Registrar venta')!.disabled).toBe(true);

    fixture.componentInstance.submitSale();
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(fixture.componentInstance.saleError()).toBe('La cantidad admite hasta 9 dígitos.');

    setInputValue('.quantity-input', '999999999');
    expect(buttonByText('Registrar venta')!.disabled).toBe(false);
  });

  it('rejects an opening amount over 9 digits and accepts 999999999', () => {
    createComponent();
    flushShopLoad({ session: null });

    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '#opening-amount',
    );
    expect(input?.max).toBe('999999999');

    setInputValue('#opening-amount', '9999999999');
    expect(fixture.componentInstance.openCashForm.controls.openingAmount.hasError('max')).toBe(
      true,
    );

    buttonByText('Abrir caja')!.click();
    fixture.detectChanges();

    expect(text()).toContain('El monto admite hasta 9 dígitos.');
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/cash-sessions`);

    setInputValue('#opening-amount', '999999999');
    expect(fixture.componentInstance.openCashForm.controls.openingAmount.valid).toBe(true);

    buttonByText('Abrir caja')!.click();
    fixture.detectChanges();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/cash-sessions`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ openingAmount: 999999999 });
    request.flush(openSession);
    fixture.detectChanges();

    expect(text()).toContain('Caja abierta');
  });

  it('rejects a counted amount over 9 digits', () => {
    createComponent();
    flushShopLoad();

    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '#counted-amount',
    );
    expect(input?.max).toBe('999999999');

    setInputValue('#counted-amount', '9999999999');
    openCloseCashDetails();
    buttonByText('Confirmar cierre')!.click();
    fixture.detectChanges();

    expect(fixture.componentInstance.closeCashForm.controls.countedAmount.hasError('max')).toBe(
      true,
    );
    expect(text()).toContain('El monto admite hasta 9 dígitos.');
    httpMock.expectNone(`${environment.apiUrl}/api/v1/shops/1/cash-sessions/3/close`);
  });

  it('computes the change for cash payments and hides it for other payment methods', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    setInputValue('#cash-received', '10');
    expect(text()).toContain('Vuelto: S/ 6.50');

    setSelectValue('#payment-method', 'YAPE');
    expect((fixture.nativeElement as HTMLElement).querySelector('#cash-received')).toBeNull();
    expect(text()).not.toContain('Vuelto');

    setSelectValue('#payment-method', 'CASH');
    expect(text()).toContain('Vuelto: S/ 6.50');
  });

  it('shows the missing amount when the cash received is below the total', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    setInputValue('#cash-received', '2');
    expect(text()).toContain('Falta S/ 1.50');
    expect(text()).not.toContain('Vuelto:');

    expect(buttonByText('Registrar venta')!.disabled).toBe(false);
  });

  it('shows a message for a received amount over 9 digits without blocking the sale', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
      '#cash-received',
    );
    expect(input?.max).toBe('999999999');

    setInputValue('#cash-received', '1000000000');
    expect(text()).toContain('El monto admite hasta 9 dígitos.');
    expect(text()).not.toContain('Vuelto:');
    expect(buttonByText('Registrar venta')!.disabled).toBe(false);
  });

  it('clears the received cash after a successful sale', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    setInputValue('#cash-received', '10');
    expect(text()).toContain('Vuelto: S/ 6.50');

    buttonByText('Registrar venta')!.click();
    fixture.detectChanges();

    const saleRequest = httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/1/sales`);
    expect(saleRequest.request.body).toEqual({
      paymentType: 'CASH',
      paymentMethod: 'CASH',
      items: [{ productId: 1, quantity: 1 }],
    });
    saleRequest.flush({
      id: 50,
      total: 3.5,
      paymentType: 'CASH',
      paymentMethod: 'CASH',
      cashSessionId: 3,
      createdAt: '2026-01-01T10:00:00Z',
      items: [],
    } satisfies Sale);
    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/shops/1/cash-sessions/current`)
      .flush(openSession);
    fixture.detectChanges();

    expect(fixture.componentInstance.receivedAmount()).toBeNull();
    expect(text()).not.toContain('Vuelto:');
  });

  it('labels sub-cent received amounts below the total as missing instead of change', () => {
    createComponent();
    flushShopLoad();
    productButton('Coca Cola').click();
    fixture.detectChanges();

    setInputValue('#cash-received', '3.499');
    expect(text()).toContain('Falta S/ 0.00');
    expect(text()).not.toContain('Vuelto:');
  });
});
