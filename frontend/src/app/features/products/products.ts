import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subject, catchError, combineLatest, forkJoin, map, of, startWith, switchMap } from 'rxjs';
import {
  CatalogService,
  Product,
  ProductInput,
  StockMovementInput,
  StockMovementType,
} from '../../core/catalog/catalog.service';
import { ShopContextService } from '../../core/shop/shop-context.service';
import { SolesPipe } from '../../shared/soles.pipe';

const PRICE_PATTERN = /^\d+(\.\d{1,2})?$/;
const DEFAULT_ERROR_MESSAGE = 'No se pudo completar la operación.';

export function extractApiError(error: unknown): string {
  const detail = (error as { error?: { detail?: unknown } } | null)?.error?.detail;
  return typeof detail === 'string' && detail.trim() !== '' ? detail : DEFAULT_ERROR_MESSAGE;
}

interface CatalogView {
  products: Product[];
  balances: Record<number, number>;
}

@Component({
  selector: 'app-products',
  imports: [ReactiveFormsModule, SolesPipe],
  templateUrl: './products.html',
  styleUrl: './products.scss',
})
export class Products {
  private readonly catalog = inject(CatalogService);
  private readonly shopContext = inject(ShopContextService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);

  private readonly reloadTrigger = new Subject<void>();
  private currentShopId: number | null = null;

  readonly selectedShopId = this.shopContext.selectedShopId;
  readonly selectedMembership = this.shopContext.selectedMembership;
  readonly isOwner = computed(() => this.selectedMembership()?.role === 'OWNER');

  readonly products = signal<Product[]>([]);
  readonly balances = signal<Record<number, number>>({});
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly productPanelOpen = signal(false);
  readonly editingProduct = signal<Product | null>(null);
  readonly savingProduct = signal(false);
  readonly productError = signal<string | null>(null);

  readonly stockTarget = signal<Product | null>(null);
  readonly savingMovement = signal(false);
  readonly movementError = signal<string | null>(null);

  readonly productForm = this.fb.group({
    name: ['', [Validators.required, Validators.pattern(/\S/)]],
    category: [''],
    salePrice: [
      null as number | null,
      [Validators.required, Validators.min(0), Validators.pattern(PRICE_PATTERN)],
    ],
    costPrice: [null as number | null, [Validators.min(0), Validators.pattern(PRICE_PATTERN)]],
    active: [true],
  });

  readonly movementForm = this.fb.group({
    movementType: ['INITIAL' as StockMovementType],
    quantity: [null as number | null],
    note: [''],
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
            this.closeProductPanel();
            this.closeStockPanel();
            this.products.set([]);
            this.balances.set({});
          }

          this.error.set(null);

          if (shopId === null) {
            this.loading.set(false);
            return of(null);
          }

          this.loading.set(true);
          return this.catalog.listProducts(shopId).pipe(
            switchMap((products) => {
              if (products.length === 0) {
                return of<CatalogView>({ products, balances: {} });
              }

              return forkJoin(
                products.map((product) =>
                  this.catalog
                    .getStock(shopId, product.id)
                    .pipe(map((stock) => [product.id, stock.balance] as const)),
                ),
              ).pipe(
                map((entries) => ({
                  products,
                  balances: Object.fromEntries(entries) as Record<number, number>,
                })),
              );
            }),
            catchError((error: unknown) => {
              this.error.set(extractApiError(error));
              this.products.set([]);
              this.balances.set({});
              return of(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((view) => {
        if (view !== null) {
          this.products.set(view.products);
          this.balances.set(view.balances);
        }
        this.loading.set(false);
      });
  }

  balanceFor(productId: number): number | null {
    return this.balances()[productId] ?? null;
  }

  openCreate(): void {
    if (!this.isOwner()) {
      return;
    }

    this.editingProduct.set(null);
    this.productError.set(null);
    this.closeStockPanel();
    this.productForm.reset({
      name: '',
      category: '',
      salePrice: null,
      costPrice: null,
      active: true,
    });
    this.productPanelOpen.set(true);
  }

  openEdit(product: Product): void {
    if (!this.isOwner()) {
      return;
    }

    this.editingProduct.set(product);
    this.productError.set(null);
    this.closeStockPanel();
    this.productForm.reset({
      name: product.name,
      category: product.category ?? '',
      salePrice: product.salePrice,
      costPrice: product.costPrice,
      active: product.active,
    });
    this.productPanelOpen.set(true);
  }

  closeProductPanel(): void {
    this.productPanelOpen.set(false);
    this.editingProduct.set(null);
    this.productError.set(null);
  }

  submitProduct(): void {
    if (!this.isOwner() || this.savingProduct()) {
      return;
    }

    if (this.productForm.invalid) {
      this.productForm.markAllAsTouched();
      return;
    }

    const shopId = this.selectedShopId();
    if (shopId === null) {
      return;
    }

    const raw = this.productForm.getRawValue();
    if (raw.salePrice === null) {
      this.productForm.controls.salePrice.markAsTouched();
      return;
    }

    const name = (raw.name ?? '').trim();
    if (name === '') {
      this.productForm.controls.name.markAsTouched();
      return;
    }

    const category = (raw.category ?? '').trim();
    const input: ProductInput = {
      name,
      category: category === '' ? null : category,
      salePrice: raw.salePrice,
      costPrice: raw.costPrice === null ? null : raw.costPrice,
    };

    const editing = this.editingProduct();
    if (editing !== null) {
      input.active = raw.active ?? true;
    }

    this.savingProduct.set(true);
    this.productError.set(null);

    const request$ =
      editing === null
        ? this.catalog.createProduct(shopId, input)
        : this.catalog.updateProduct(shopId, editing.id, input);

    request$.subscribe({
      next: () => {
        this.savingProduct.set(false);
        this.closeProductPanel();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.savingProduct.set(false);
        this.productError.set(extractApiError(error));
      },
    });
  }

  openStock(product: Product): void {
    if (!this.isOwner()) {
      return;
    }

    this.closeProductPanel();
    this.stockTarget.set(product);
    this.movementError.set(null);
    this.movementForm.reset({
      movementType: 'INITIAL',
      quantity: null,
      note: '',
    });
  }

  closeStockPanel(): void {
    this.stockTarget.set(null);
    this.movementError.set(null);
  }

  clearMovementError(): void {
    this.movementError.set(null);
  }

  submitMovement(): void {
    if (!this.isOwner() || this.savingMovement()) {
      return;
    }

    const shopId = this.selectedShopId();
    const target = this.stockTarget();
    if (shopId === null || target === null) {
      return;
    }

    const { movementType, quantity, note } = this.movementForm.getRawValue();
    if (movementType === null) {
      this.movementError.set('Seleccioná un tipo de movimiento.');
      return;
    }
    const validationError = this.validateMovement(movementType, quantity);
    if (validationError !== null) {
      this.movementError.set(validationError);
      return;
    }
    if (quantity === null) {
      return;
    }

    const trimmedNote = (note ?? '').trim();
    const input: StockMovementInput = {
      movementType,
      quantity,
      ...(trimmedNote !== '' ? { note: trimmedNote } : {}),
    };

    this.savingMovement.set(true);
    this.movementError.set(null);

    this.catalog.registerMovement(shopId, target.id, input).subscribe({
      next: () => {
        this.savingMovement.set(false);
        this.closeStockPanel();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.savingMovement.set(false);
        this.movementError.set(extractApiError(error));
      },
    });
  }

  private validateMovement(type: StockMovementType, quantity: number | null): string | null {
    if (quantity === null || quantity === undefined || Number.isNaN(quantity)) {
      return 'Ingresá una cantidad.';
    }
    if (type === 'ADJUSTMENT') {
      return quantity === 0 ? 'Para Ajuste la cantidad debe ser distinta de 0.' : null;
    }
    return quantity > 0 ? null : 'La cantidad debe ser mayor a 0.';
  }
}
