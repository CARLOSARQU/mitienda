import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import {
  Observable,
  Subject,
  catchError,
  combineLatest,
  forkJoin,
  map,
  of,
  startWith,
  switchMap,
} from 'rxjs';
import {
  Customer,
  CustomerInput,
  CustomersService,
  CustomerUpdateInput,
} from '../../core/customers/customers.service';
import {
  CreditMovement,
  CreditMovementType,
  CreditService,
  CustomerDebt,
  PaymentInput,
} from '../../core/credit/credit.service';
import { PaymentMethod } from '../../core/sales/sales.service';
import { ShopContextService } from '../../core/shop/shop-context.service';
import { MAX_NINE_DIGIT_MESSAGE, MAX_NINE_DIGIT_VALUE } from '../../shared/input-limits';
import { SolesPipe } from '../../shared/soles.pipe';
import { extractApiError } from '../products/products';

const PHONE_PATTERN = /^(?:\+?51)?9\d{8}$/;
const MAX_PHONE_DIGITS = 11;
const PAYMENT_AMOUNT_PATTERN = /^-?\d{1,9}(\.\d{1,2})?$/;
const DEFAULT_CUSTOMER_VALIDATION_ERROR = 'Revisá los datos del cliente.';
const PAYMENT_NOT_FOUND_ERROR = 'No se encontró el cliente.';

interface CreditView {
  customers: Customer[];
  debts: Record<number, number>;
}

interface CustomerDetailView {
  debt: CustomerDebt;
  movements: CreditMovement[];
}

function validateOptionalPhone(control: AbstractControl): ValidationErrors | null {
  const raw = typeof control.value === 'string' ? control.value.trim() : '';
  if (raw === '') {
    return null;
  }
  return PHONE_PATTERN.test(raw) ? null : { phone: true };
}

function apiStatus(error: unknown): number | null {
  const status = (error as { status?: unknown } | null)?.status;
  return typeof status === 'number' ? status : null;
}

export function sanitizeCustomerPhoneInput(raw: string): string {
  const hasPlus = raw.trimStart().startsWith('+');
  const digits = raw.replace(/\D/g, '').slice(0, MAX_PHONE_DIGITS);
  return (hasPlus ? '+' : '') + digits;
}

export function paymentMethodLabel(method: PaymentMethod | null): string {
  switch (method) {
    case 'CASH':
      return 'Efectivo';
    case 'YAPE':
      return 'Yape';
    case 'PLIN':
      return 'Plin';
    case 'OTHER':
      return 'Otro';
    default:
      return '';
  }
}

export function movementTypeLabel(type: CreditMovementType): string {
  return type === 'CHARGE' ? 'Fiado' : 'Pago';
}

export function formatMovementDate(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }
  return date.toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' });
}

export function normalizeWhatsAppPhone(phone: string): string {
  const digits = phone.replace(/\D/g, '');
  if (/^9\d{8}$/.test(digits)) {
    return `51${digits}`;
  }
  return digits;
}

export function buildWhatsAppUrl(phone: string, message: string): string {
  return `https://wa.me/${normalizeWhatsAppPhone(phone)}?text=${encodeURIComponent(message)}`;
}

export function buildDebtReminderMessage(name: string, shopName: string, balance: number): string {
  return `Hola ${name}, te recuerdo tu deuda en ${shopName}: S/ ${balance.toFixed(2)}. ¡Gracias!`;
}

export function hasCustomerPhone(customer: Customer): boolean {
  return customer.phone !== null && customer.phone.trim() !== '';
}

@Component({
  selector: 'app-credit',
  imports: [ReactiveFormsModule, SolesPipe],
  templateUrl: './credit.html',
  styleUrl: './credit.scss',
})
export class Credit {
  private readonly customersService = inject(CustomersService);
  private readonly creditService = inject(CreditService);
  private readonly shopContext = inject(ShopContextService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);

  private readonly reloadTrigger = new Subject<void>();
  private readonly detailTrigger = new Subject<void>();
  private currentShopId: number | null = null;

  readonly selectedShopId = this.shopContext.selectedShopId;
  readonly selectedMembership = this.shopContext.selectedMembership;
  readonly shopName = computed(() => this.selectedMembership()?.shopName ?? '');

  readonly customers = signal<Customer[]>([]);
  readonly debts = signal<Record<number, number>>({});
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly debtorsOnly = signal(false);

  readonly visibleCustomers = computed(() => {
    if (!this.debtorsOnly()) {
      return this.customers();
    }
    const debts = this.debts();
    return this.customers().filter((customer) => (debts[customer.id] ?? 0) > 0);
  });

  readonly panelOpen = signal(false);
  readonly editingCustomer = signal<Customer | null>(null);
  readonly saving = signal(false);
  readonly formError = signal<string | null>(null);

  readonly selectedCustomerId = signal<number | null>(null);
  readonly detailDebt = signal<CustomerDebt | null>(null);
  readonly movements = signal<CreditMovement[]>([]);
  readonly detailLoading = signal(false);
  readonly detailError = signal<string | null>(null);

  readonly paying = signal(false);
  readonly paymentError = signal<string | null>(null);
  readonly paymentSuccess = signal<string | null>(null);

  readonly customerForm = this.fb.group({
    name: ['', [Validators.required, Validators.pattern(/\S/)]],
    phone: ['', [validateOptionalPhone]],
    active: [true],
  });

  readonly paymentForm = this.fb.group({
    amount: [
      null as number | null,
      [
        Validators.required,
        Validators.min(0.01),
        Validators.max(MAX_NINE_DIGIT_VALUE),
        Validators.pattern(PAYMENT_AMOUNT_PATTERN),
      ],
    ],
    paymentMethod: ['CASH' as PaymentMethod, Validators.required],
    note: [''],
  });

  readonly paymentMethods: { value: PaymentMethod; label: string }[] = [
    { value: 'CASH', label: 'Efectivo' },
    { value: 'YAPE', label: 'Yape' },
    { value: 'PLIN', label: 'Plin' },
    { value: 'OTHER', label: 'Otro' },
  ];

  readonly maxNineDigitMessage = MAX_NINE_DIGIT_MESSAGE;

  readonly selectedCustomer = computed(() => {
    const customerId = this.selectedCustomerId();
    if (customerId === null) {
      return null;
    }
    return this.customers().find((customer) => customer.id === customerId) ?? null;
  });

  readonly detailBalance = computed(() => {
    const detail = this.detailDebt();
    if (detail !== null) {
      return detail.balance;
    }
    const customerId = this.selectedCustomerId();
    if (customerId === null) {
      return null;
    }
    return this.debts()[customerId] ?? null;
  });

  readonly whatsAppUrl = computed(() => {
    const customer = this.selectedCustomer();
    const balance = this.detailDebt()?.balance ?? null;
    if (customer === null || balance === null || balance <= 0 || !hasCustomerPhone(customer)) {
      return null;
    }
    const phone = customer.phone;
    if (phone === null) {
      return null;
    }
    return buildWhatsAppUrl(
      phone,
      buildDebtReminderMessage(customer.name, this.shopName(), balance),
    );
  });

  readonly whatsAppHint = computed(() => {
    const customer = this.selectedCustomer();
    if (customer === null) {
      return null;
    }
    if (!hasCustomerPhone(customer)) {
      return 'Agregá un teléfono al cliente para enviar el recordatorio.';
    }
    const balance = this.detailDebt()?.balance ?? null;
    if (balance === null) {
      return null;
    }
    return balance <= 0 ? 'Sin deuda para recordar.' : null;
  });

  constructor() {
    this.detailTrigger
      .pipe(
        startWith(void 0),
        switchMap(() => {
          const shopId = this.selectedShopId();
          const customerId = this.selectedCustomerId();
          this.detailError.set(null);

          if (shopId === null || customerId === null) {
            this.detailDebt.set(null);
            this.movements.set([]);
            this.detailLoading.set(false);
            return of<CustomerDetailView | null>(null);
          }

          this.detailLoading.set(true);
          return forkJoin({
            debt: this.creditService.getDebt(shopId, customerId),
            movements: this.creditService.listMovements(shopId, customerId),
          }).pipe(
            catchError((error: unknown) => {
              this.detailError.set(extractApiError(error));
              this.detailDebt.set(null);
              this.movements.set([]);
              return of<CustomerDetailView | null>(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((detail) => {
        if (detail !== null) {
          this.detailDebt.set(detail.debt);
          this.movements.set(detail.movements);
        }
        this.detailLoading.set(false);
      });

    combineLatest([toObservable(this.selectedShopId), this.reloadTrigger.pipe(startWith(void 0))])
      .pipe(
        switchMap(([shopId]) => {
          if (shopId !== this.currentShopId) {
            this.currentShopId = shopId;
            this.resetForShopChange();
          }

          this.error.set(null);

          if (shopId === null) {
            this.loading.set(false);
            return of<CreditView | null>(null);
          }

          this.loading.set(true);
          return this.customersService.listCustomers(shopId).pipe(
            switchMap((customers) => {
              if (customers.length === 0) {
                return of<CreditView>({ customers, debts: {} });
              }

              return forkJoin(
                customers.map((customer) =>
                  this.creditService
                    .getDebt(shopId, customer.id)
                    .pipe(map((debt) => [customer.id, debt.balance] as const)),
                ),
              ).pipe(
                map((entries) => ({
                  customers,
                  debts: Object.fromEntries(entries) as Record<number, number>,
                })),
              );
            }),
            catchError((error: unknown) => {
              this.error.set(extractApiError(error));
              this.customers.set([]);
              this.debts.set({});
              this.selectedCustomerId.set(null);
              this.detailDebt.set(null);
              this.movements.set([]);
              this.detailTrigger.next();
              return of<CreditView | null>(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((view) => {
        if (view !== null) {
          this.customers.set(view.customers);
          this.debts.set(view.debts);

          const selectedId = this.selectedCustomerId();
          if (
            selectedId !== null &&
            !view.customers.some((customer) => customer.id === selectedId)
          ) {
            this.selectedCustomerId.set(null);
            this.detailDebt.set(null);
            this.movements.set([]);
            this.detailTrigger.next();
          }
        }
        this.loading.set(false);
      });
  }

  debtFor(customerId: number): number {
    return this.debts()[customerId] ?? 0;
  }

  onDebtorsOnlyChange(event: Event): void {
    this.debtorsOnly.set((event.target as HTMLInputElement).checked);
  }

  listWhatsAppUrl(customer: Customer): string | null {
    const balance = this.debtFor(customer.id);
    const phone = customer.phone;
    if (balance <= 0 || phone === null || phone.trim() === '') {
      return null;
    }
    return buildWhatsAppUrl(
      phone,
      buildDebtReminderMessage(customer.name, this.shopName(), balance),
    );
  }

  abs(value: number): number {
    return Math.abs(value);
  }

  movementAmountLabel(movement: CreditMovement): string {
    const sign = movement.movementType === 'CHARGE' ? '+' : '−';
    return `${sign} S/ ${Math.abs(movement.amount).toFixed(2)}`;
  }

  formatMovementDate(value: string): string {
    return formatMovementDate(value);
  }

  movementTypeLabel(type: CreditMovementType): string {
    return movementTypeLabel(type);
  }

  paymentMethodLabel(method: PaymentMethod | null): string {
    return paymentMethodLabel(method);
  }

  reload(): void {
    this.reloadTrigger.next();
  }

  reloadDetail(): void {
    this.detailTrigger.next();
  }

  toggleCreate(): void {
    if (this.panelOpen() && this.editingCustomer() === null) {
      this.closeCustomerPanel();
      return;
    }

    this.editingCustomer.set(null);
    this.formError.set(null);
    this.customerForm.reset({ name: '', phone: '', active: true });
    this.panelOpen.set(true);
  }

  openEdit(customer: Customer): void {
    this.editingCustomer.set(customer);
    this.formError.set(null);
    this.customerForm.reset({
      name: customer.name,
      phone: customer.phone ?? '',
      active: customer.active,
    });
    this.panelOpen.set(true);
  }

  closeCustomerPanel(): void {
    this.panelOpen.set(false);
    this.editingCustomer.set(null);
    this.formError.set(null);
  }

  onCustomerPhoneInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    const sanitized = sanitizeCustomerPhoneInput(input.value);
    if (input.value !== sanitized) {
      input.value = sanitized;
    }
    this.customerForm.controls.phone.setValue(sanitized, { emitEvent: false });
  }

  submitCustomer(): void {
    if (this.saving()) {
      return;
    }

    const shopId = this.selectedShopId();
    if (shopId === null) {
      return;
    }

    if (this.customerForm.invalid) {
      this.customerForm.markAllAsTouched();
      return;
    }

    const raw = this.customerForm.getRawValue();
    const name = (raw.name ?? '').trim();
    const phone = (raw.phone ?? '').trim();

    if (name === '') {
      this.customerForm.controls.name.markAsTouched();
      return;
    }

    if (phone !== '' && !PHONE_PATTERN.test(phone)) {
      this.customerForm.controls.phone.markAsTouched();
      return;
    }

    const editing = this.editingCustomer();
    let request$: Observable<Customer>;
    if (editing === null) {
      const input: CustomerInput = {
        name,
        phone: phone === '' ? null : phone,
      };
      request$ = this.customersService.createCustomer(shopId, input);
    } else {
      const input: CustomerUpdateInput = {
        name,
        phone: phone === '' ? '' : phone,
        active: raw.active ?? true,
      };
      request$ = this.customersService.updateCustomer(shopId, editing.id, input);
    }

    this.saving.set(true);
    this.formError.set(null);

    request$.subscribe({
      next: () => {
        this.saving.set(false);
        this.closeCustomerPanel();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        const detail = extractApiError(error);
        this.formError.set(
          detail.trim() === 'Validation failed' ? DEFAULT_CUSTOMER_VALIDATION_ERROR : detail,
        );
      },
    });
  }

  selectCustomer(customer: Customer): void {
    this.selectedCustomerId.set(customer.id);
    this.detailDebt.set(null);
    this.movements.set([]);
    this.detailError.set(null);
    this.detailLoading.set(true);
    this.paymentForm.reset({ amount: null, paymentMethod: 'CASH', note: '' });
    this.paymentError.set(null);
    this.paymentSuccess.set(null);
    this.detailTrigger.next();
  }

  paymentExceedsDebt(): boolean {
    const amount = this.paymentForm.controls.amount.value;
    const balance = this.detailBalance();
    return (
      typeof amount === 'number' &&
      Number.isFinite(amount) &&
      balance !== null &&
      balance > 0 &&
      amount > balance
    );
  }

  submitPayment(): void {
    if (this.paying()) {
      return;
    }

    const shopId = this.selectedShopId();
    const customer = this.selectedCustomer();
    if (shopId === null || customer === null) {
      return;
    }

    if (this.paymentForm.invalid) {
      this.paymentForm.markAllAsTouched();
      return;
    }

    const raw = this.paymentForm.getRawValue();
    const amount = raw.amount;
    if (amount === null || !Number.isFinite(amount) || amount < 0.01) {
      this.paymentForm.controls.amount.markAsTouched();
      return;
    }

    if (amount > MAX_NINE_DIGIT_VALUE) {
      this.paymentForm.controls.amount.markAsTouched();
      return;
    }

    const paymentMethod = raw.paymentMethod;
    if (paymentMethod === null) {
      this.paymentForm.controls.paymentMethod.markAsTouched();
      return;
    }

    const note = (raw.note ?? '').trim();
    const input: PaymentInput = {
      amount,
      paymentMethod,
      ...(note === '' ? {} : { note }),
    };

    this.paying.set(true);
    this.paymentError.set(null);
    this.paymentSuccess.set(null);

    this.creditService.registerPayment(shopId, customer.id, input).subscribe({
      next: () => {
        this.paying.set(false);
        this.paymentSuccess.set(`Pago registrado: S/ ${amount.toFixed(2)}`);
        this.paymentForm.reset({ amount: null, paymentMethod, note: '' });
        this.detailTrigger.next();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.paying.set(false);
        if (apiStatus(error) === 404) {
          this.paymentError.set(PAYMENT_NOT_FOUND_ERROR);
          return;
        }
        this.paymentError.set(extractApiError(error));
      },
    });
  }

  private resetForShopChange(): void {
    this.panelOpen.set(false);
    this.editingCustomer.set(null);
    this.saving.set(false);
    this.formError.set(null);
    this.customerForm.reset({ name: '', phone: '', active: true });

    this.customers.set([]);
    this.debts.set({});
    this.debtorsOnly.set(false);
    this.selectedCustomerId.set(null);
    this.detailDebt.set(null);
    this.movements.set([]);
    this.detailError.set(null);
    this.detailLoading.set(false);
    this.paymentForm.reset({ amount: null, paymentMethod: 'CASH', note: '' });
    this.paying.set(false);
    this.paymentError.set(null);
    this.paymentSuccess.set(null);
    this.detailTrigger.next();
  }
}
