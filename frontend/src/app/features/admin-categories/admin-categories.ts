import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subject, catchError, of, startWith, switchMap } from 'rxjs';
import { Category } from '../../core/catalog/catalog.service';
import { CategoryService } from '../../core/catalog/category.service';
import { extractApiError } from '../products/products';

@Component({
  selector: 'app-admin-categories',
  imports: [ReactiveFormsModule],
  templateUrl: './admin-categories.html',
  styleUrl: './admin-categories.scss',
})
export class AdminCategories {
  private readonly categoryService = inject(CategoryService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);

  private readonly reloadTrigger = new Subject<void>();

  readonly categories = signal<Category[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly panelOpen = signal(false);
  readonly editingCategory = signal<Category | null>(null);
  readonly saving = signal(false);
  readonly formError = signal<string | null>(null);

  readonly categoryForm = this.fb.group({
    name: ['', [Validators.required, Validators.pattern(/\S/)]],
  });

  constructor() {
    this.reloadTrigger
      .pipe(
        startWith(void 0),
        switchMap(() => {
          this.error.set(null);
          this.loading.set(true);
          return this.categoryService.listCategories().pipe(
            catchError((error: unknown) => {
              this.error.set(extractApiError(error));
              this.categories.set([]);
              return of(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((categories) => {
        if (categories !== null) {
          this.categories.set(
            [...categories].sort((first, second) => first.name.localeCompare(second.name)),
          );
        }
        this.loading.set(false);
      });
  }

  reload(): void {
    this.reloadTrigger.next();
  }

  toggleCreate(): void {
    if (this.panelOpen() && this.editingCategory() === null) {
      this.closePanel();
      return;
    }

    this.editingCategory.set(null);
    this.formError.set(null);
    this.categoryForm.reset({ name: '' });
    this.panelOpen.set(true);
  }

  openEdit(category: Category): void {
    this.editingCategory.set(category);
    this.formError.set(null);
    this.categoryForm.reset({ name: category.name });
    this.panelOpen.set(true);
  }

  closePanel(): void {
    this.panelOpen.set(false);
    this.editingCategory.set(null);
    this.formError.set(null);
  }

  submit(): void {
    if (this.saving()) {
      return;
    }

    if (this.categoryForm.invalid) {
      this.categoryForm.markAllAsTouched();
      return;
    }

    const name = (this.categoryForm.controls.name.value ?? '').trim();
    if (name === '') {
      this.categoryForm.controls.name.markAsTouched();
      return;
    }

    const editing = this.editingCategory();
    this.saving.set(true);
    this.formError.set(null);

    const request$ =
      editing === null
        ? this.categoryService.createCategory(name)
        : this.categoryService.updateCategory(editing.id, name);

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
