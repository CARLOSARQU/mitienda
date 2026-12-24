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
import { AdminShop, AdminShopInput, AdminShopsService } from '../../core/admin/admin-shops.service';
import { extractApiError } from '../products/products';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function validateOptionalEmail(control: AbstractControl): ValidationErrors | null {
  const raw = typeof control.value === 'string' ? control.value.trim() : '';
  if (raw === '') {
    return null;
  }
  return EMAIL_PATTERN.test(raw) ? null : { email: true };
}

@Component({
  selector: 'app-admin-shops',
  imports: [ReactiveFormsModule],
  templateUrl: './admin-shops.html',
  styleUrl: './admin-shops.scss',
})
export class AdminShops {
  private readonly adminShops = inject(AdminShopsService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);

  private readonly reloadTrigger = new Subject<void>();

  readonly shops = signal<AdminShop[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly panelOpen = signal(false);
  readonly saving = signal(false);
  readonly formError = signal<string | null>(null);

  readonly shopForm = this.fb.group({
    name: ['', [Validators.required, Validators.pattern(/\S/)]],
    usesCashDrawer: [true],
    owner: this.fb.group({
      phone: ['', [Validators.required, Validators.pattern(/\S/)]],
      fullName: ['', [Validators.required, Validators.pattern(/\S/)]],
      email: ['', [validateOptionalEmail]],
      password: ['', [Validators.required, Validators.minLength(8)]],
    }),
  });

  constructor() {
    this.reloadTrigger
      .pipe(
        startWith(void 0),
        switchMap(() => {
          this.error.set(null);
          this.loading.set(true);
          return this.adminShops.listShops().pipe(
            catchError((error: unknown) => {
              this.error.set(extractApiError(error));
              this.shops.set([]);
              return of(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((shops) => {
        if (shops !== null) {
          this.shops.set(shops);
        }
        this.loading.set(false);
      });
  }

  reload(): void {
    this.reloadTrigger.next();
  }

  toggleCreate(): void {
    if (this.panelOpen()) {
      this.closePanel();
      return;
    }

    this.formError.set(null);
    this.resetForm();
    this.panelOpen.set(true);
  }

  closePanel(): void {
    this.panelOpen.set(false);
    this.formError.set(null);
  }

  submit(): void {
    if (this.saving()) {
      return;
    }

    if (this.shopForm.invalid) {
      this.shopForm.markAllAsTouched();
      return;
    }

    const raw = this.shopForm.getRawValue();
    const name = (raw.name ?? '').trim();
    const phone = (raw.owner.phone ?? '').trim();
    const fullName = (raw.owner.fullName ?? '').trim();
    const email = (raw.owner.email ?? '').trim();
    const password = raw.owner.password ?? '';

    if (name === '') {
      this.shopForm.controls.name.markAsTouched();
      return;
    }

    if (phone === '') {
      this.shopForm.controls.owner.controls.phone.markAsTouched();
      return;
    }

    if (fullName === '') {
      this.shopForm.controls.owner.controls.fullName.markAsTouched();
      return;
    }

    if (email !== '' && !EMAIL_PATTERN.test(email)) {
      this.shopForm.controls.owner.controls.email.markAsTouched();
      return;
    }

    if (password.length < 8) {
      this.shopForm.controls.owner.controls.password.markAsTouched();
      return;
    }

    const input: AdminShopInput = {
      name,
      usesCashDrawer: raw.usesCashDrawer ?? true,
      owner: {
        phone,
        fullName,
        email: email === '' ? null : email,
        password,
      },
    };

    this.saving.set(true);
    this.formError.set(null);

    this.adminShops.createShop(input).subscribe({
      next: () => {
        this.saving.set(false);
        this.resetForm();
        this.closePanel();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        this.formError.set(extractApiError(error));
      },
    });
  }

  private resetForm(): void {
    this.shopForm.reset({
      name: '',
      usesCashDrawer: true,
      owner: { phone: '', fullName: '', email: '', password: '' },
    });
  }
}
