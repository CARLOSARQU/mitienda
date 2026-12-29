import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subject, catchError, combineLatest, forkJoin, of, startWith, switchMap } from 'rxjs';
import { CatalogService, Product } from '../../core/catalog/catalog.service';
import { steppedQuantity, unitPriceSuffix, unitShortLabel } from '../../core/catalog/product-units';
import { Customer, CustomersService } from '../../core/customers/customers.service';
import {
  CashSession,
  PaymentMethod,
  PaymentType,
  Sale,
  SaleInput,
  SalesService,
} from '../../core/sales/sales.service';
import { Shop, ShopContextService } from '../../core/shop/shop-context.service';
import { ShopService } from '../../core/shop/shop.service';
import { BarcodeScanner } from '../../shared/barcode-scanner/barcode-scanner';
import {
  MAX_NINE_DIGIT_MESSAGE,
  MAX_NINE_DIGIT_VALUE,
  exceedsNineDigits,
} from '../../shared/input-limits';
import { SolesPipe } from '../../shared/soles.pipe';
import { extractApiError } from '../products/products';

export interface CartItem {
  product: Product;
  quantity: number;
}

const QUANTITY_LIMIT_MESSAGE = 'La cantidad admite hasta 9 dígitos.';

interface ShopLoadView {
  shop: Shop;
  products: Product[];
  session: CashSession | null;
  customers: Customer[];
}

function roundTwo(value: number): number {
  return Math.round((value + Number.EPSILON) * 100) / 100;
}

function lineSubtotal(item: CartItem): number {
  if (!Number.isFinite(item.quantity) || item.quantity <= 0) {
    return 0;
  }
  return roundTwo(item.product.salePrice * item.quantity);
}

function apiStatus(error: unknown): number | null {
  const status = (error as { status?: unknown } | null)?.status;
  return typeof status === 'number' ? status : null;
}

@Component({
  selector: 'app-sell',
  imports: [ReactiveFormsModule, SolesPipe, BarcodeScanner],
  templateUrl: './sell.html',
  styleUrl: './sell.scss',
})
export class Sell {
  private readonly catalog = inject(CatalogService);
  private readonly customersService = inject(CustomersService);
  private readonly sales = inject(SalesService);
  private readonly shopContext = inject(ShopContextService);
  private readonly shopService = inject(ShopService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);

  private readonly reloadTrigger = new Subject<void>();
  private currentShopId: number | null = null;

  readonly selectedShopId = this.shopContext.selectedShopId;

  readonly shop = signal<Shop | null>(null);
  readonly activeProducts = signal<Product[]>([]);
  readonly customers = signal<Customer[]>([]);
  readonly cashSession = signal<CashSession | null>(null);
  readonly closeResult = signal<CashSession | null>(null);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly scannerOpen = signal(false);
  readonly barcodeHint = signal<string | null>(null);
  readonly productSearch = signal('');

  readonly cart = signal<CartItem[]>([]);
  readonly paymentType = signal<PaymentType>('CASH');
  readonly paymentMethod = signal<PaymentMethod>('CASH');
  readonly customerId = signal<number | null>(null);
  readonly receivedAmount = signal<number | null>(null);

  readonly submitting = signal(false);
  readonly saleError = signal<string | null>(null);
  readonly lastSale = signal<Sale | null>(null);

  readonly opening = signal(false);
  readonly openError = signal<string | null>(null);
  readonly closing = signal(false);
  readonly closeError = signal<string | null>(null);

  readonly scanForm = this.fb.group({
    barcode: [''],
  });

  readonly openCashForm = this.fb.group({
    openingAmount: [
      null as number | null,
      [Validators.required, Validators.min(0), Validators.max(MAX_NINE_DIGIT_VALUE)],
    ],
  });

  readonly closeCashForm = this.fb.group({
    countedAmount: [
      null as number | null,
      [Validators.required, Validators.min(0), Validators.max(MAX_NINE_DIGIT_VALUE)],
    ],
  });

  readonly usesCashDrawer = computed(() => this.shop()?.usesCashDrawer === true);

  readonly unitPriceSuffix = unitPriceSuffix;
  readonly maxNineDigitMessage = MAX_NINE_DIGIT_MESSAGE;
  readonly quantityLimitMessage = QUANTITY_LIMIT_MESSAGE;

  readonly activeCustomers = computed(() => this.customers().filter((customer) => customer.active));

  readonly filteredProducts = computed(() => {
    const query = this.productSearch().trim().toLowerCase();
    const products = this.activeProducts();
    if (query === '') {
      return products;
    }
    return products.filter((product) => product.name.toLowerCase().includes(query));
  });

  readonly hasExceededQuantity = computed(() =>
    this.cart().some((item) => exceedsNineDigits(item.quantity)),
  );

  readonly hasInvalidQuantity = computed(() =>
    this.cart().some(
      (item) =>
        !Number.isFinite(item.quantity) || item.quantity <= 0 || exceedsNineDigits(item.quantity),
    ),
  );

  readonly total = computed(() =>
    roundTwo(this.cart().reduce((sum, item) => sum + lineSubtotal(item), 0)),
  );

  readonly requiresOpenCashSession = computed(
    () => this.usesCashDrawer() && this.paymentType() === 'CASH' && this.cashSession() === null,
  );

  readonly missingCreditCustomer = computed(() => {
    if (this.paymentType() !== 'CREDIT') {
      return false;
    }
    const customerId = this.customerId();
    return (
      customerId === null || !this.activeCustomers().some((customer) => customer.id === customerId)
    );
  });

  readonly canSubmit = computed(
    () =>
      !this.submitting() &&
      this.cart().length > 0 &&
      !this.hasInvalidQuantity() &&
      !this.requiresOpenCashSession() &&
      !this.missingCreditCustomer(),
  );

  readonly isCashPayment = computed(
    () => this.paymentType() === 'CASH' && this.paymentMethod() === 'CASH',
  );

  readonly receivedAmountError = computed(() => {
    if (!this.isCashPayment()) {
      return null;
    }
    const received = this.receivedAmount();
    if (received === null || !Number.isFinite(received)) {
      return null;
    }
    if (received < 0) {
      return 'Ingresá un monto válido.';
    }
    if (exceedsNineDigits(received)) {
      return MAX_NINE_DIGIT_MESSAGE;
    }
    return null;
  });

  readonly changeDue = computed(() => {
    if (!this.isCashPayment() || this.receivedAmountError() !== null) {
      return null;
    }
    const received = this.receivedAmount();
    if (received === null) {
      return null;
    }
    return roundTwo(received - this.total());
  });

  readonly changeIsShort = computed(() => {
    if (this.changeDue() === null) {
      return false;
    }
    const received = this.receivedAmount();
    return received !== null && received < this.total();
  });

  constructor() {
    combineLatest([
      toObservable(this.selectedShopId),
      this.reloadTrigger.pipe(startWith(undefined)),
    ])
      .pipe(
        switchMap(([shopId]) => {
          if (shopId !== this.currentShopId) {
            this.currentShopId = shopId;
            this.resetForShopChange();
          }

          this.error.set(null);

          if (shopId === null) {
            this.loading.set(false);
            return of(null);
          }

          this.loading.set(true);
          return this.shopService.getShop(shopId).pipe(
            switchMap((shop) => {
              const session$ = shop.usesCashDrawer
                ? this.sales.getCurrentCashSession(shopId)
                : of(null);
              const customers$ = this.customersService
                .listCustomers(shopId)
                .pipe(catchError(() => of([])));

              return forkJoin({
                shop: of(shop),
                products: this.catalog.listProducts(shopId),
                session: session$,
                customers: customers$,
              });
            }),
            catchError((error: unknown) => {
              this.error.set(extractApiError(error));
              this.shop.set(null);
              this.activeProducts.set([]);
              this.cashSession.set(null);
              this.customers.set([]);
              return of(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((view) => {
        if (view !== null) {
          this.shop.set(view.shop);
          this.activeProducts.set(view.products.filter((product) => product.active));
          this.cashSession.set(view.session);
          this.customers.set(view.customers);
        }
        this.loading.set(false);
      });
  }

  reload(): void {
    this.reloadTrigger.next();
  }

  onProductSearchInput(event: Event): void {
    this.productSearch.set((event.target as HTMLInputElement).value);
  }

  clearBarcodeHint(): void {
    this.barcodeHint.set(null);
  }

  openScanner(): void {
    this.barcodeHint.set(null);
    this.scannerOpen.set(true);
  }

  closeScanner(): void {
    this.scannerOpen.set(false);
  }

  onBarcodeEnter(event: Event): void {
    event.preventDefault();
    this.processBarcode();
  }

  onBarcodeDetected(barcode: string): void {
    this.scannerOpen.set(false);
    const trimmed = barcode.trim();
    if (trimmed === '') {
      return;
    }
    this.scanForm.controls.barcode.setValue(trimmed);
    this.processBarcode();
  }

  processBarcode(): void {
    const code = (this.scanForm.controls.barcode.value ?? '').trim();
    this.barcodeHint.set(null);
    if (code === '') {
      return;
    }

    const product = this.activeProducts().find((candidate) => candidate.barcode === code);
    if (product === undefined) {
      this.barcodeHint.set('No hay un producto con ese código en esta tienda.');
      return;
    }

    this.addToCart(product);
    this.scanForm.controls.barcode.setValue('');
  }

  addToCart(product: Product): void {
    this.cart.update((items) => {
      const existing = items.find((item) => item.product.id === product.id);
      if (existing === undefined) {
        return [...items, { product, quantity: 1 }];
      }
      return items.map((item) =>
        item.product.id === product.id
          ? {
              ...item,
              quantity: Number.isFinite(item.quantity) && item.quantity > 0 ? item.quantity + 1 : 1,
            }
          : item,
      );
    });
    this.saleError.set(null);
    this.lastSale.set(null);
  }

  removeFromCart(productId: number): void {
    this.cart.update((items) => items.filter((item) => item.product.id !== productId));
  }

  incrementQuantity(productId: number): void {
    const item = this.cart().find((candidate) => candidate.product.id === productId);
    if (item === undefined) {
      return;
    }
    this.setQuantity(productId, steppedQuantity(item.quantity, item.product.unit, 1));
  }

  decrementQuantity(productId: number): void {
    const item = this.cart().find((candidate) => candidate.product.id === productId);
    if (item === undefined) {
      return;
    }
    this.setQuantity(productId, steppedQuantity(item.quantity, item.product.unit, -1));
  }

  onQuantityInput(productId: number, event: Event): void {
    const raw = (event.target as HTMLInputElement).value.trim();
    const quantity = raw === '' ? Number.NaN : Number(raw);
    this.setQuantity(productId, quantity);
  }

  quantityValue(item: CartItem): number | string {
    return Number.isFinite(item.quantity) ? item.quantity : '';
  }

  quantityAriaLabel(item: CartItem): string {
    const short = unitShortLabel(item.product.unit);
    return short === ''
      ? `Cantidad de ${item.product.name}`
      : `Cantidad de ${item.product.name} (${short})`;
  }

  subtotalFor(item: CartItem): number {
    return lineSubtotal(item);
  }

  onReceivedInput(event: Event): void {
    const raw = (event.target as HTMLInputElement).value.trim();
    if (raw === '') {
      this.receivedAmount.set(null);
      return;
    }
    const received = Number(raw);
    this.receivedAmount.set(Number.isFinite(received) ? received : null);
  }

  receivedValue(): number | string {
    const received = this.receivedAmount();
    return received === null ? '' : received;
  }

  abs(value: number): number {
    return Math.abs(value);
  }

  setPaymentType(type: PaymentType): void {
    this.paymentType.set(type);
    this.saleError.set(null);
  }

  setPaymentMethod(method: PaymentMethod): void {
    this.paymentMethod.set(method);
  }

  onPaymentMethodChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value;
    if (value === 'CASH' || value === 'YAPE' || value === 'PLIN' || value === 'OTHER') {
      this.setPaymentMethod(value);
    }
  }

  onCustomerChange(event: Event): void {
    const raw = (event.target as HTMLSelectElement).value;
    if (raw === '') {
      this.customerId.set(null);
      return;
    }
    const parsed = Number(raw);
    this.customerId.set(Number.isFinite(parsed) ? parsed : null);
  }

  submitSale(): void {
    if (this.submitting()) {
      return;
    }

    const shopId = this.selectedShopId();
    if (shopId === null) {
      return;
    }

    const items = this.cart().map((item) => ({
      productId: item.product.id,
      quantity: item.quantity,
    }));
    if (items.length === 0) {
      return;
    }

    if (this.hasInvalidQuantity()) {
      this.saleError.set(
        this.hasExceededQuantity()
          ? this.quantityLimitMessage
          : 'Revisá las cantidades del carrito: deben ser mayores a 0.',
      );
      return;
    }

    let input: SaleInput;
    if (this.paymentType() === 'CASH') {
      if (this.requiresOpenCashSession()) {
        this.saleError.set('Abrí la caja para vender al contado.');
        return;
      }
      input = {
        paymentType: 'CASH',
        paymentMethod: this.paymentMethod(),
        items,
      };
    } else {
      const customerId = this.customerId();
      if (
        customerId === null ||
        !this.activeCustomers().some((customer) => customer.id === customerId)
      ) {
        this.saleError.set('Elegí un cliente para vender al fiado.');
        return;
      }
      input = {
        paymentType: 'CREDIT',
        customerId,
        items,
      };
    }

    this.submitting.set(true);
    this.saleError.set(null);
    this.lastSale.set(null);

    this.sales.createSale(shopId, input).subscribe({
      next: (sale) => {
        this.submitting.set(false);
        this.lastSale.set(sale);
        this.cart.set([]);
        this.receivedAmount.set(null);
        if (this.usesCashDrawer()) {
          this.sales.getCurrentCashSession(shopId).subscribe({
            next: (session) => this.cashSession.set(session),
            error: () => undefined,
          });
        }
      },
      error: (error: unknown) => {
        this.submitting.set(false);
        if (apiStatus(error) === 409 && this.paymentType() === 'CASH') {
          this.saleError.set('No hay una caja abierta.');
          return;
        }
        this.saleError.set(extractApiError(error));
      },
    });
  }

  submitOpenSession(): void {
    const shopId = this.selectedShopId();
    if (shopId === null || this.opening()) {
      return;
    }

    if (this.openCashForm.invalid) {
      this.openCashForm.markAllAsTouched();
      return;
    }

    const openingAmount = this.openCashForm.controls.openingAmount.value;
    if (openingAmount === null) {
      this.openCashForm.markAllAsTouched();
      return;
    }

    this.opening.set(true);
    this.openError.set(null);

    this.sales.openCashSession(shopId, openingAmount).subscribe({
      next: (session) => {
        this.opening.set(false);
        this.cashSession.set(session);
        this.closeResult.set(null);
        this.closeError.set(null);
        this.openCashForm.reset({ openingAmount: null });
      },
      error: (error: unknown) => {
        this.opening.set(false);
        if (apiStatus(error) === 409) {
          this.openError.set('Ya hay una caja abierta.');
          return;
        }
        this.openError.set(extractApiError(error));
      },
    });
  }

  submitCloseSession(): void {
    const shopId = this.selectedShopId();
    const session = this.cashSession();
    if (shopId === null || session === null || this.closing()) {
      return;
    }

    if (this.closeCashForm.invalid) {
      this.closeCashForm.markAllAsTouched();
      return;
    }

    const countedAmount = this.closeCashForm.controls.countedAmount.value;
    if (countedAmount === null) {
      this.closeCashForm.markAllAsTouched();
      return;
    }

    this.closing.set(true);
    this.closeError.set(null);

    this.sales.closeCashSession(shopId, session.id, countedAmount).subscribe({
      next: (closed) => {
        this.closing.set(false);
        this.cashSession.set(null);
        this.closeResult.set(closed);
        this.openError.set(null);
        this.closeCashForm.reset({ countedAmount: null });
      },
      error: (error: unknown) => {
        this.closing.set(false);
        const status = apiStatus(error);
        if (status === 409) {
          this.closeError.set('La caja ya fue cerrada.');
          return;
        }
        if (status === 404) {
          this.closeError.set('No se encontró la sesión de caja.');
          return;
        }
        this.closeError.set(extractApiError(error));
      },
    });
  }

  private setQuantity(productId: number, quantity: number): void {
    this.cart.update((items) =>
      items.map((item) => (item.product.id === productId ? { ...item, quantity } : item)),
    );
  }

  private resetForShopChange(): void {
    this.shop.set(null);
    this.activeProducts.set([]);
    this.customers.set([]);
    this.cashSession.set(null);
    this.closeResult.set(null);
    this.error.set(null);
    this.scannerOpen.set(false);
    this.barcodeHint.set(null);
    this.productSearch.set('');
    this.scanForm.reset({ barcode: '' });
    this.cart.set([]);
    this.paymentType.set('CASH');
    this.paymentMethod.set('CASH');
    this.customerId.set(null);
    this.receivedAmount.set(null);
    this.submitting.set(false);
    this.saleError.set(null);
    this.lastSale.set(null);
    this.opening.set(false);
    this.openError.set(null);
    this.closing.set(false);
    this.closeError.set(null);
    this.openCashForm.reset({ openingAmount: null });
    this.closeCashForm.reset({ countedAmount: null });
  }
}
