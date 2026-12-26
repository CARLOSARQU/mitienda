import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Subject, catchError, combineLatest, forkJoin, map, of, startWith, switchMap } from 'rxjs';
import {
  CatalogService,
  Category,
  Product,
  ProductInput,
  ProductUnit,
  StockMovementInput,
  StockMovementType,
} from '../../core/catalog/catalog.service';
import { CategoryService } from '../../core/catalog/category.service';
import {
  formatQuantity,
  unitLongLabel,
  unitOptionLabel,
  unitPriceSuffix,
  unitShortLabel,
} from '../../core/catalog/product-units';
import { ShopContextService } from '../../core/shop/shop-context.service';
import { BarcodeScanner } from '../../shared/barcode-scanner/barcode-scanner';
import { exceedsNineDigits } from '../../shared/input-limits';
import { SolesPipe } from '../../shared/soles.pipe';

export { unitLongLabel, unitShortLabel } from '../../core/catalog/product-units';

const PRICE_PATTERN = /^\d{1,9}(\.\d{1,2})?$/;
const BARCODE_PATTERN = /^\d{8,14}$/;
const MOVEMENT_QUANTITY_LIMIT_MESSAGE = 'La cantidad admite hasta 9 dígitos.';
const DEFAULT_ERROR_MESSAGE = 'No se pudo completar la operación.';

function validateBarcode(control: AbstractControl): ValidationErrors | null {
  const value = typeof control.value === 'string' ? control.value.trim() : '';
  if (value === '' || BARCODE_PATTERN.test(value)) {
    return null;
  }
  return { barcode: true };
}

export function extractApiError(error: unknown): string {
  const detail = (error as { error?: { detail?: unknown } } | null)?.error?.detail;
  return typeof detail === 'string' && detail.trim() !== '' ? detail : DEFAULT_ERROR_MESSAGE;
}

export function parseOptionalId(value: unknown): number | null {
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : null;
  }
  if (typeof value === 'string' && value.trim() !== '') {
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : null;
  }
  return null;
}

interface CatalogView {
  products: Product[];
  balances: Record<number, number>;
}

@Component({
  selector: 'app-products',
  imports: [ReactiveFormsModule, SolesPipe, BarcodeScanner],
  templateUrl: './products.html',
  styleUrl: './products.scss',
})
export class Products {
  private readonly catalog = inject(CatalogService);
  private readonly categoryService = inject(CategoryService);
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
  readonly categories = signal<Category[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly productPanelOpen = signal(false);
  readonly editingProduct = signal<Product | null>(null);
  readonly savingProduct = signal(false);
  readonly productError = signal<string | null>(null);
  readonly lookupHint = signal<string | null>(null);
  readonly lookupError = signal<string | null>(null);
  readonly lookingUp = signal(false);
  readonly scannerOpen = signal(false);

  readonly stockTarget = signal<Product | null>(null);
  readonly savingMovement = signal(false);
  readonly movementError = signal<string | null>(null);

  readonly units: ProductUnit[] = ['UNIT', 'KG', 'G', 'L', 'ML'];
  readonly unitShortLabel = unitShortLabel;
  readonly unitLongLabel = unitLongLabel;
  readonly unitOptionLabel = unitOptionLabel;
  readonly unitPriceSuffix = unitPriceSuffix;

  readonly productForm = this.fb.group({
    barcode: ['', [validateBarcode]],
    name: ['', [Validators.required, Validators.pattern(/\S/)]],
    categoryId: [null as number | null],
    unit: ['UNIT' as ProductUnit],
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
            this.categories.set([]);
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

    toObservable(this.selectedShopId)
      .pipe(
        switchMap((shopId) => {
          if (shopId === null) {
            return of<Category[]>([]);
          }
          return this.categoryService.listCategories().pipe(catchError(() => of<Category[]>([])));
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((categories) => {
        this.categories.set(categories);
      });
  }

  balanceFor(productId: number): number | null {
    return this.balances()[productId] ?? null;
  }

  stockDisplay(product: Product): string {
    const balance = this.balanceFor(product.id);
    if (balance === null) {
      return '—';
    }
    return formatQuantity(balance, product.unit);
  }

  openCreate(): void {
    if (!this.isOwner()) {
      return;
    }

    this.editingProduct.set(null);
    this.productError.set(null);
    this.lookupHint.set(null);
    this.lookupError.set(null);
    this.closeStockPanel();
    this.productForm.reset({
      barcode: '',
      name: '',
      categoryId: null,
      unit: 'UNIT',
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
    this.lookupHint.set(null);
    this.lookupError.set(null);
    this.closeStockPanel();
    this.productForm.reset({
      barcode: product.barcode ?? '',
      name: product.name,
      categoryId: product.category?.id ?? null,
      unit: product.unit,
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
    this.lookupHint.set(null);
    this.lookupError.set(null);
    this.scannerOpen.set(false);
  }

  onBarcodeEnter(event: Event): void {
    event.preventDefault();
    this.lookupBarcode();
  }

  openScanner(): void {
    this.lookupHint.set(null);
    this.lookupError.set(null);
    this.scannerOpen.set(true);
  }

  closeScanner(): void {
    this.scannerOpen.set(false);
  }

  onBarcodeDetected(barcode: string): void {
    this.scannerOpen.set(false);
    const trimmed = barcode.trim();
    if (trimmed === '') {
      return;
    }

    const barcodeControl = this.productForm.controls.barcode;
    barcodeControl.setValue(trimmed);
    barcodeControl.markAsTouched();
    this.lookupBarcode();
  }

  lookupBarcode(): void {
    if (this.lookingUp()) {
      return;
    }

    const raw = (this.productForm.controls.barcode.value ?? '').trim();
    this.lookupHint.set(null);
    this.lookupError.set(null);

    if (raw === '') {
      this.lookupHint.set('Ingresá un código de barras para buscar.');
      return;
    }

    if (!BARCODE_PATTERN.test(raw)) {
      this.lookupHint.set('El código de barras debe tener entre 8 y 14 dígitos.');
      return;
    }

    this.lookingUp.set(true);
    this.catalog.lookupBarcode(raw).subscribe({
      next: (found) => {
        this.lookingUp.set(false);
        const controls = this.productForm.controls;
        let filled = false;

        if ((controls.name.value ?? '').trim() === '') {
          controls.name.setValue(found.name);
          filled = true;
        }

        const currentCategoryId: unknown = controls.categoryId.value;
        if (
          (currentCategoryId === null ||
            currentCategoryId === undefined ||
            currentCategoryId === '') &&
          found.category !== null
        ) {
          controls.categoryId.setValue(found.category.id);
          filled = true;
        }

        this.lookupHint.set(
          filled
            ? `Encontrado: ${found.name}. Se completaron los campos vacíos.`
            : `Encontrado: ${found.name}.`,
        );
      },
      error: (error: unknown) => {
        this.lookingUp.set(false);
        const status = (error as { status?: unknown } | null)?.status;
        if (status === 404) {
          this.lookupHint.set(
            'Ese código no está en el catálogo maestro. Podés cargar el producto manualmente.',
          );
          return;
        }
        this.lookupError.set(extractApiError(error));
      },
    });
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

    const barcode = (raw.barcode ?? '').trim();
    if (barcode !== '' && !BARCODE_PATTERN.test(barcode)) {
      this.productForm.controls.barcode.markAsTouched();
      return;
    }

    const input: ProductInput = {
      name,
      categoryId: parseOptionalId(raw.categoryId),
      barcode: barcode === '' ? null : barcode,
      unit: raw.unit ?? 'UNIT',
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
    if (quantity === null || quantity === undefined || !Number.isFinite(quantity)) {
      return 'Ingresá una cantidad.';
    }
    if (exceedsNineDigits(quantity)) {
      return MOVEMENT_QUANTITY_LIMIT_MESSAGE;
    }
    if (type === 'ADJUSTMENT') {
      return quantity === 0 ? 'Para Ajuste la cantidad debe ser distinta de 0.' : null;
    }
    return quantity > 0 ? null : 'La cantidad debe ser mayor a 0.';
  }
}
