import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Subject, catchError, of, startWith, switchMap } from 'rxjs';
import {
  CatalogProduct,
  CatalogProductInput,
  CatalogService,
  Category,
} from '../../core/catalog/catalog.service';
import { CategoryService } from '../../core/catalog/category.service';
import { BarcodeScanner } from '../../shared/barcode-scanner/barcode-scanner';
import { extractApiError, parseOptionalId } from '../products/products';

const BARCODE_PATTERN = /^\d{8,14}$/;

function validateRequiredBarcode(control: AbstractControl): ValidationErrors | null {
  const value = typeof control.value === 'string' ? control.value.trim() : '';
  if (value === '') {
    return { required: true };
  }
  return BARCODE_PATTERN.test(value) ? null : { barcode: true };
}

@Component({
  selector: 'app-master-catalog',
  imports: [ReactiveFormsModule, BarcodeScanner],
  templateUrl: './master-catalog.html',
  styleUrl: './master-catalog.scss',
})
export class MasterCatalog {
  private readonly catalog = inject(CatalogService);
  private readonly categoryService = inject(CategoryService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);

  private readonly reloadTrigger = new Subject<void>();

  readonly products = signal<CatalogProduct[]>([]);
  readonly categories = signal<Category[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly activeQuery = signal('');

  readonly panelOpen = signal(false);
  readonly editingProduct = signal<CatalogProduct | null>(null);
  readonly saving = signal(false);
  readonly formError = signal<string | null>(null);
  readonly scannerOpen = signal(false);

  readonly searchForm = this.fb.group({
    query: [''],
  });

  readonly productForm = this.fb.group({
    barcode: ['', [validateRequiredBarcode]],
    name: ['', [Validators.required, Validators.pattern(/\S/)]],
    categoryId: [null as number | null],
  });

  constructor() {
    this.categoryService
      .listCategories()
      .pipe(
        catchError(() => of<Category[]>([])),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((categories) => {
        this.categories.set(categories);
      });

    this.reloadTrigger
      .pipe(
        startWith(void 0),
        switchMap(() => {
          this.error.set(null);
          this.loading.set(true);
          return this.catalog.listCatalogProducts(this.activeQuery()).pipe(
            catchError((error: unknown) => {
              this.error.set(extractApiError(error));
              this.products.set([]);
              return of(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((products) => {
        if (products !== null) {
          this.products.set(products);
        }
        this.loading.set(false);
      });
  }

  search(): void {
    const trimmed = (this.searchForm.controls.query.value ?? '').trim();
    this.searchForm.controls.query.setValue(trimmed);
    this.activeQuery.set(trimmed);
    this.reloadTrigger.next();
  }

  toggleCreate(): void {
    if (this.panelOpen() && this.editingProduct() === null) {
      this.closePanel();
      return;
    }

    this.editingProduct.set(null);
    this.formError.set(null);
    this.productForm.reset({ barcode: '', name: '', categoryId: null });
    this.panelOpen.set(true);
  }

  openEdit(product: CatalogProduct): void {
    this.editingProduct.set(product);
    this.formError.set(null);
    this.productForm.reset({
      barcode: product.barcode,
      name: product.name,
      categoryId: product.category?.id ?? null,
    });
    this.panelOpen.set(true);
  }

  closePanel(): void {
    this.panelOpen.set(false);
    this.editingProduct.set(null);
    this.formError.set(null);
    this.scannerOpen.set(false);
  }

  openScanner(): void {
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
  }

  onBarcodeEnter(event: Event): void {
    event.preventDefault();
  }

  submit(): void {
    if (this.saving()) {
      return;
    }

    if (this.productForm.invalid) {
      this.productForm.markAllAsTouched();
      return;
    }

    const raw = this.productForm.getRawValue();
    const barcode = (raw.barcode ?? '').trim();
    const name = (raw.name ?? '').trim();

    if (!BARCODE_PATTERN.test(barcode)) {
      this.productForm.controls.barcode.markAsTouched();
      return;
    }

    if (name === '') {
      this.productForm.controls.name.markAsTouched();
      return;
    }

    const input: CatalogProductInput = {
      barcode,
      name,
      categoryId: parseOptionalId(raw.categoryId),
    };

    const editing = this.editingProduct();
    this.saving.set(true);
    this.formError.set(null);

    const request$ =
      editing === null
        ? this.catalog.createCatalogProduct(input)
        : this.catalog.updateCatalogProduct(editing.id, input);

    request$.subscribe({
      next: () => {
        this.saving.set(false);
        this.closePanel();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        this.formError.set(extractApiError(error));
      },
    });
  }
}
