import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { Subject, catchError, combineLatest, of, startWith, switchMap } from 'rxjs';
import { SaleHistoryEntry, SalesService } from '../../core/sales/sales.service';
import { ShopContextService } from '../../core/shop/shop-context.service';
import { SolesPipe } from '../../shared/soles.pipe';
import { extractApiError } from '../products/products';

export type PaymentCategoryKey = 'efectivo' | 'yape' | 'plin' | 'otro' | 'fiado';

export interface PaymentBreakdownEntry {
  key: PaymentCategoryKey;
  label: string;
  amount: number;
}

export interface SalesDaySummary {
  count: number;
  total: number;
  breakdown: PaymentBreakdownEntry[];
}

const PAYMENT_CATEGORIES: readonly { key: PaymentCategoryKey; label: string }[] = [
  { key: 'efectivo', label: 'Efectivo' },
  { key: 'yape', label: 'Yape' },
  { key: 'plin', label: 'Plin' },
  { key: 'otro', label: 'Otro' },
  { key: 'fiado', label: 'Fiado' },
];

function roundMoney(value: number): number {
  return Math.round((value + Number.EPSILON) * 100) / 100;
}

function paymentCategory(
  sale: Pick<SaleHistoryEntry, 'paymentType' | 'paymentMethod'>,
): PaymentCategoryKey {
  if (sale.paymentType === 'CREDIT') {
    return 'fiado';
  }

  switch (sale.paymentMethod) {
    case 'CASH':
      return 'efectivo';
    case 'YAPE':
      return 'yape';
    case 'PLIN':
      return 'plin';
    default:
      return 'otro';
  }
}

export function formatLocalDate(date: Date): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function localDayRange(dateValue: string | Date): { from: string; to: string } {
  const [year, month, day] =
    typeof dateValue === 'string'
      ? dateValue.split('-').map(Number)
      : [dateValue.getFullYear(), dateValue.getMonth() + 1, dateValue.getDate()];
  const from = new Date(year, month - 1, day, 0, 0, 0);
  const to = new Date(year, month - 1, day + 1, 0, 0, 0);
  return { from: from.toISOString(), to: to.toISOString() };
}

export function formatSaleTime(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return '—';
  }
  return date.toLocaleTimeString('es-PE', {
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  });
}

export function formatSaleQuantity(quantity: number): string {
  if (!Number.isFinite(quantity)) {
    return '0';
  }
  const trimmed = quantity.toFixed(9).replace(/\.?0+$/, '');
  return trimmed === '' || trimmed === '-0' ? '0' : trimmed;
}

export function salePaymentLabel(
  sale: Pick<SaleHistoryEntry, 'paymentType' | 'paymentMethod'>,
): string {
  if (sale.paymentType === 'CREDIT') {
    return 'Fiado';
  }

  switch (sale.paymentMethod) {
    case 'CASH':
      return 'Efectivo';
    case 'YAPE':
      return 'Yape';
    case 'PLIN':
      return 'Plin';
    case 'OTHER':
      return 'Otro';
    default:
      return 'Otro';
  }
}

export function buildSalesSummary(sales: SaleHistoryEntry[]): SalesDaySummary {
  const totals: Record<PaymentCategoryKey, number> = {
    efectivo: 0,
    yape: 0,
    plin: 0,
    otro: 0,
    fiado: 0,
  };
  let total = 0;

  for (const sale of sales) {
    const amount = Number.isFinite(sale.total) ? sale.total : 0;
    total += amount;
    totals[paymentCategory(sale)] += amount;
  }

  const breakdown = PAYMENT_CATEGORIES.map(({ key, label }) => ({
    key,
    label,
    amount: roundMoney(totals[key]),
  })).filter((entry) => entry.amount > 0);

  return {
    count: sales.length,
    total: roundMoney(total),
    breakdown,
  };
}

@Component({
  selector: 'app-sales-history',
  imports: [SolesPipe],
  templateUrl: './sales-history.html',
  styleUrl: './sales-history.scss',
})
export class SalesHistory {
  private readonly salesService = inject(SalesService);
  private readonly shopContext = inject(ShopContextService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly reloadTrigger = new Subject<void>();
  private currentShopId: number | null = null;

  readonly selectedShopId = this.shopContext.selectedShopId;
  readonly selectedDate = signal(formatLocalDate(new Date()));

  readonly sales = signal<SaleHistoryEntry[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly summary = computed(() => buildSalesSummary(this.sales()));

  constructor() {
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
            return of<SaleHistoryEntry[] | null>(null);
          }

          this.loading.set(true);
          const range = localDayRange(this.selectedDate());
          return this.salesService.listSales(shopId, range).pipe(
            catchError((error: unknown) => {
              this.error.set(extractApiError(error));
              this.sales.set([]);
              return of<SaleHistoryEntry[] | null>(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((entries) => {
        if (entries !== null) {
          this.sales.set(entries);
        }
        this.loading.set(false);
      });
  }

  reload(): void {
    this.reloadTrigger.next();
  }

  onDateChange(event: Event): void {
    const input = event.target as HTMLInputElement;
    const value = input.value;
    if (value.trim() === '') {
      input.value = this.selectedDate();
      return;
    }
    this.selectedDate.set(value);
    this.reloadTrigger.next();
  }

  formatTime(value: string): string {
    return formatSaleTime(value);
  }

  formatQuantity(quantity: number): string {
    return formatSaleQuantity(quantity);
  }

  paymentLabel(sale: SaleHistoryEntry): string {
    return salePaymentLabel(sale);
  }

  detailLabel(sale: SaleHistoryEntry): string {
    const count = sale.items.length;
    return count === 1 ? 'Ver detalle (1 ítem)' : `Ver detalle (${count} ítems)`;
  }

  private resetForShopChange(): void {
    this.sales.set([]);
    this.error.set(null);
    this.loading.set(false);
  }
}
