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
  BottleBalance,
  BottleMovement,
  BottleMovementInput,
  BottleMovementType,
  BottlesService,
} from '../../core/bottles/bottles.service';
import { Customer, CustomersService } from '../../core/customers/customers.service';
import { ShopContextService } from '../../core/shop/shop-context.service';
import { MAX_NINE_DIGIT_MESSAGE, MAX_NINE_DIGIT_VALUE } from '../../shared/input-limits';
import { SolesPipe } from '../../shared/soles.pipe';
import { extractApiError } from '../products/products';

const DEPOSIT_AMOUNT_PATTERN = /^-?\d{1,9}(\.\d{1,2})?$/;
const MOVEMENT_NOT_FOUND_ERROR = 'No se encontró el cliente.';
const OVER_RETURN_HINT = 'Estás devolviendo más de lo registrado.';

interface BottleView {
  customers: Customer[];
  balances: Record<number, BottleBalance>;
}

interface CustomerDetailView {
  balance: BottleBalance;
  movements: BottleMovement[];
}

function validateInteger(control: AbstractControl): ValidationErrors | null {
  const value: unknown = control.value;
  if (value === null || value === undefined || value === '') {
    return null;
  }
  return typeof value === 'number' && Number.isFinite(value) && Number.isInteger(value)
    ? null
    : { integer: true };
}

function apiStatus(error: unknown): number | null {
  const status = (error as { status?: unknown } | null)?.status;
  return typeof status === 'number' ? status : null;
}

export function formatBottleCount(quantity: number): string {
  const absolute = Math.abs(quantity);
  return `${absolute} ${absolute === 1 ? 'botella' : 'botellas'}`;
}

export function holdingsSummary(
  balance: Pick<BottleBalance, 'bottlesHeld' | 'depositHeld'> | undefined,
): string {
  const bottlesHeld = balance?.bottlesHeld ?? 0;
  const depositHeld = balance?.depositHeld ?? 0;
  if (bottlesHeld === 0 && depositHeld === 0) {
    return 'Sin botellas';
  }
  const parts = [formatBottleCount(bottlesHeld)];
  if (depositHeld > 0) {
    parts.push(`S/ ${depositHeld.toFixed(2)} en depósito`);
  }
  return parts.join(' · ');
}

export function movementTypeLabel(type: BottleMovementType): string {
  return type === 'OUT' ? 'Entrega' : 'Devolución';
}

export function movementBottlesLabel(
  movement: Pick<BottleMovement, 'movementType' | 'bottleQty'>,
): string {
  const sign = movement.movementType === 'OUT' ? '+' : '−';
  return `${sign}${formatBottleCount(movement.bottleQty)}`;
}

export function movementDepositLabel(
  movement: Pick<BottleMovement, 'movementType' | 'depositAmount'>,
): string {
  const deposit = movement.depositAmount ?? 0;
  if (deposit === 0) {
    return '';
  }
  const sign = movement.movementType === 'OUT' ? '+' : '−';
  return `${sign} S/ ${Math.abs(deposit).toFixed(2)}`;
}

export function movementSuccessMessage(
  movementType: BottleMovementType,
  bottleQty: number,
  depositAmount: number,
): string {
  const action = movementType === 'OUT' ? 'Entrega registrada' : 'Devolución registrada';
  const parts = [formatBottleCount(bottleQty)];
  if (depositAmount > 0) {
    parts.push(`depósito S/ ${depositAmount.toFixed(2)}`);
  }
  return `${action}: ${parts.join(' · ')}`;
}

export function formatMovementDate(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }
  return date.toLocaleString('es-PE', { dateStyle: 'short', timeStyle: 'short' });
}

@Component({
  selector: 'app-bottles',
  imports: [ReactiveFormsModule, SolesPipe],
  templateUrl: './bottles.html',
  styleUrl: './bottles.scss',
})
export class Bottles {
  private readonly customersService = inject(CustomersService);
  private readonly bottlesService = inject(BottlesService);
  private readonly shopContext = inject(ShopContextService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);

  private readonly reloadTrigger = new Subject<void>();
  private readonly detailTrigger = new Subject<void>();
  private currentShopId: number | null = null;

  readonly selectedShopId = this.shopContext.selectedShopId;

  readonly customers = signal<Customer[]>([]);
  readonly balances = signal<Record<number, BottleBalance>>({});
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly selectedCustomerId = signal<number | null>(null);
  readonly detailBalance = signal<BottleBalance | null>(null);
  readonly movements = signal<BottleMovement[]>([]);
  readonly detailLoading = signal(false);
  readonly detailError = signal<string | null>(null);

  readonly movementType = signal<BottleMovementType>('OUT');
  readonly registering = signal(false);
  readonly movementError = signal<string | null>(null);
  readonly movementSuccess = signal<string | null>(null);

  readonly movementForm = this.fb.group({
    bottleQty: [
      null as number | null,
      [
        Validators.required,
        Validators.min(1),
        Validators.max(MAX_NINE_DIGIT_VALUE),
        validateInteger,
      ],
    ],
    depositAmount: [
      null as number | null,
      [
        Validators.min(0),
        Validators.max(MAX_NINE_DIGIT_VALUE),
        Validators.pattern(DEPOSIT_AMOUNT_PATTERN),
      ],
    ],
    note: [''],
  });

  readonly maxNineDigitMessage = MAX_NINE_DIGIT_MESSAGE;

  readonly selectedCustomer = computed(() => {
    const customerId = this.selectedCustomerId();
    if (customerId === null) {
      return null;
    }
    return this.customers().find((customer) => customer.id === customerId) ?? null;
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
            this.detailBalance.set(null);
            this.movements.set([]);
            this.detailLoading.set(false);
            return of<CustomerDetailView | null>(null);
          }

          this.detailLoading.set(true);
          return forkJoin({
            balance: this.bottlesService.getBalance(shopId, customerId),
            movements: this.bottlesService.listMovements(shopId, customerId),
          }).pipe(
            catchError((error: unknown) => {
              this.detailError.set(extractApiError(error));
              this.detailBalance.set(null);
              this.movements.set([]);
              return of<CustomerDetailView | null>(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((detail) => {
        if (detail !== null) {
          this.detailBalance.set(detail.balance);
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
            return of<BottleView | null>(null);
          }

          this.loading.set(true);
          return this.customersService.listCustomers(shopId).pipe(
            switchMap((customers) => {
              if (customers.length === 0) {
                return of<BottleView>({ customers, balances: {} });
              }

              return forkJoin(
                customers.map((customer) =>
                  this.bottlesService
                    .getBalance(shopId, customer.id)
                    .pipe(map((balance) => [customer.id, balance] as const)),
                ),
              ).pipe(
                map((entries) => ({
                  customers,
                  balances: Object.fromEntries(entries) as Record<number, BottleBalance>,
                })),
              );
            }),
            catchError((error: unknown) => {
              this.error.set(extractApiError(error));
              this.customers.set([]);
              this.balances.set({});
              this.selectedCustomerId.set(null);
              this.detailBalance.set(null);
              this.movements.set([]);
              this.detailTrigger.next();
              return of<BottleView | null>(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((view) => {
        if (view !== null) {
          this.customers.set(view.customers);
          this.balances.set(view.balances);

          const selectedId = this.selectedCustomerId();
          if (
            selectedId !== null &&
            !view.customers.some((customer) => customer.id === selectedId)
          ) {
            this.selectedCustomerId.set(null);
            this.detailBalance.set(null);
            this.movements.set([]);
            this.detailTrigger.next();
          }
        }
        this.loading.set(false);
      });
  }

  holdingsFor(customerId: number): string {
    return holdingsSummary(this.balances()[customerId]);
  }

  hasNoHoldings(customerId: number): boolean {
    const balance = this.balances()[customerId];
    return (balance?.bottlesHeld ?? 0) === 0 && (balance?.depositHeld ?? 0) === 0;
  }

  bottleCountLabel(quantity: number): string {
    return formatBottleCount(quantity);
  }

  movementTypeLabel(type: BottleMovementType): string {
    return movementTypeLabel(type);
  }

  movementBottlesLabel(movement: BottleMovement): string {
    return movementBottlesLabel(movement);
  }

  movementDepositLabel(movement: BottleMovement): string {
    return movementDepositLabel(movement);
  }

  formatMovementDate(value: string): string {
    return formatMovementDate(value);
  }

  submitLabel(): string {
    return this.movementType() === 'RETURNED' ? 'Registrar devolución' : 'Registrar entrega';
  }

  setMovementType(type: BottleMovementType): void {
    this.movementType.set(type);
  }

  exceedsHoldings(): boolean {
    if (this.movementType() !== 'RETURNED') {
      return false;
    }
    const balance = this.detailBalance();
    if (balance === null) {
      return false;
    }
    const raw = this.movementForm.getRawValue();
    const qty = raw.bottleQty;
    const deposit = raw.depositAmount;
    const qtyExceeds =
      typeof qty === 'number' &&
      Number.isFinite(qty) &&
      qty > Math.max(balance.bottlesHeld ?? 0, 0);
    const depositExceeds =
      typeof deposit === 'number' &&
      Number.isFinite(deposit) &&
      deposit > Math.max(balance.depositHeld ?? 0, 0);
    return qtyExceeds || depositExceeds;
  }

  overReturnHint(): string {
    return OVER_RETURN_HINT;
  }

  reload(): void {
    this.reloadTrigger.next();
  }

  reloadDetail(): void {
    this.detailTrigger.next();
  }

  selectCustomer(customer: Customer): void {
    this.selectedCustomerId.set(customer.id);
    this.detailBalance.set(null);
    this.movements.set([]);
    this.detailError.set(null);
    this.detailLoading.set(true);
    this.resetMovementFields();
    this.movementError.set(null);
    this.movementSuccess.set(null);
    this.detailTrigger.next();
  }

  submitMovement(): void {
    if (this.registering()) {
      return;
    }

    const shopId = this.selectedShopId();
    const customer = this.selectedCustomer();
    if (shopId === null || customer === null) {
      return;
    }

    if (this.movementForm.invalid) {
      this.movementForm.markAllAsTouched();
      return;
    }

    const raw = this.movementForm.getRawValue();
    const bottleQty = raw.bottleQty;
    if (
      typeof bottleQty !== 'number' ||
      !Number.isFinite(bottleQty) ||
      !Number.isInteger(bottleQty) ||
      bottleQty < 1 ||
      bottleQty > MAX_NINE_DIGIT_VALUE
    ) {
      this.movementForm.controls.bottleQty.markAsTouched();
      return;
    }

    const depositAmount = raw.depositAmount ?? 0;
    if (
      typeof depositAmount !== 'number' ||
      !Number.isFinite(depositAmount) ||
      depositAmount < 0 ||
      depositAmount > MAX_NINE_DIGIT_VALUE
    ) {
      this.movementForm.controls.depositAmount.markAsTouched();
      return;
    }

    const movementType = this.movementType();
    const note = (raw.note ?? '').trim();
    const input: BottleMovementInput = {
      movementType,
      bottleQty,
      depositAmount,
      ...(note === '' ? {} : { note }),
    };

    this.registering.set(true);
    this.movementError.set(null);
    this.movementSuccess.set(null);

    this.bottlesService.registerMovement(shopId, customer.id, input).subscribe({
      next: () => {
        this.registering.set(false);
        this.movementSuccess.set(movementSuccessMessage(movementType, bottleQty, depositAmount));
        this.resetMovementFields();
        this.detailTrigger.next();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.registering.set(false);
        if (apiStatus(error) === 404) {
          this.movementError.set(MOVEMENT_NOT_FOUND_ERROR);
          return;
        }
        this.movementError.set(extractApiError(error));
      },
    });
  }

  private resetMovementFields(): void {
    this.movementForm.reset({ bottleQty: null, depositAmount: null, note: '' });
    this.movementType.set('OUT');
  }

  private resetForShopChange(): void {
    this.customers.set([]);
    this.balances.set({});
    this.selectedCustomerId.set(null);
    this.detailBalance.set(null);
    this.movements.set([]);
    this.detailError.set(null);
    this.detailLoading.set(false);
    this.resetMovementFields();
    this.registering.set(false);
    this.movementError.set(null);
    this.movementSuccess.set(null);
    this.detailTrigger.next();
  }
}
