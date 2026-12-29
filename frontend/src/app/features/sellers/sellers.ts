import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Subject, catchError, combineLatest, of, startWith, switchMap } from 'rxjs';
import { Seller, SellerInput, SellersService } from '../../core/sellers/sellers.service';
import { ShopContextService } from '../../core/shop/shop-context.service';
import { extractApiError } from '../products/products';

const PHONE_PATTERN = /^(?:\+?51)?9\d{8}$/;
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const MAX_PHONE_DIGITS = 11;
const DEFAULT_CREATE_VALIDATION_ERROR = 'Revisá los datos del vendedor.';
const RESET_NOT_FOUND_ERROR = 'No se encontró el vendedor.';

function validatePhone(control: AbstractControl): ValidationErrors | null {
  const raw = typeof control.value === 'string' ? control.value.trim() : '';
  if (raw === '') {
    return null;
  }
  return PHONE_PATTERN.test(raw) ? null : { phone: true };
}

function validateOptionalEmail(control: AbstractControl): ValidationErrors | null {
  const raw = typeof control.value === 'string' ? control.value.trim() : '';
  if (raw === '') {
    return null;
  }
  return EMAIL_PATTERN.test(raw) ? null : { email: true };
}

function apiStatus(error: unknown): number | null {
  const status = (error as { status?: unknown } | null)?.status;
  return typeof status === 'number' ? status : null;
}

export function sanitizeSellerPhoneInput(raw: string): string {
  const hasPlus = raw.trimStart().startsWith('+');
  const digits = raw.replace(/\D/g, '').slice(0, MAX_PHONE_DIGITS);
  return (hasPlus ? '+' : '') + digits;
}

@Component({
  selector: 'app-sellers',
  imports: [ReactiveFormsModule],
  templateUrl: './sellers.html',
  styleUrl: './sellers.scss',
})
export class Sellers {
  private readonly sellersService = inject(SellersService);
  private readonly shopContext = inject(ShopContextService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);

  private readonly reloadTrigger = new Subject<void>();
  private currentShopId: number | null = null;

  readonly selectedShopId = this.shopContext.selectedShopId;
  readonly selectedMembership = this.shopContext.selectedMembership;
  readonly isOwner = computed(() => this.selectedMembership()?.role === 'OWNER');

  readonly sellers = signal<Seller[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  readonly panelOpen = signal(false);
  readonly saving = signal(false);
  readonly formError = signal<string | null>(null);

  readonly resetTarget = signal<Seller | null>(null);
  readonly resetting = signal(false);
  readonly resetError = signal<string | null>(null);
  readonly resetSuccess = signal<string | null>(null);

  readonly sellerForm = this.fb.group({
    phone: ['', [Validators.required, validatePhone]],
    fullName: ['', [Validators.required, Validators.pattern(/\S/)]],
    email: ['', [validateOptionalEmail]],
    password: ['', [Validators.required, Validators.minLength(8)]],
  });

  readonly resetForm = this.fb.group({
    password: ['', [Validators.required, Validators.minLength(8)]],
  });

  constructor() {
    combineLatest([
      toObservable(this.selectedShopId),
      toObservable(this.isOwner),
      this.reloadTrigger.pipe(startWith(void 0)),
    ])
      .pipe(
        switchMap(([shopId, owner]) => {
          if (shopId !== this.currentShopId) {
            this.currentShopId = shopId;
            this.resetForShopChange();
          }

          this.error.set(null);

          if (shopId === null || !owner) {
            this.loading.set(false);
            this.sellers.set([]);
            return of<Seller[] | null>(null);
          }

          this.loading.set(true);
          return this.sellersService.listSellers(shopId).pipe(
            catchError((error: unknown) => {
              this.error.set(extractApiError(error));
              this.sellers.set([]);
              return of<Seller[] | null>(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((list) => {
        if (list !== null) {
          this.sellers.set(list);
        }
        this.loading.set(false);
      });
  }

  reload(): void {
    this.reloadTrigger.next();
  }

  toggleCreate(): void {
    if (this.panelOpen()) {
      this.closeCreate();
      return;
    }

    this.closeReset();
    this.formError.set(null);
    this.sellerForm.reset({ phone: '', fullName: '', email: '', password: '' });
    this.panelOpen.set(true);
  }

  closeCreate(): void {
    this.panelOpen.set(false);
    this.formError.set(null);
  }

  onPhoneInput(event: Event): void {
    const input = event.target as HTMLInputElement;
    const sanitized = sanitizeSellerPhoneInput(input.value);
    if (input.value !== sanitized) {
      input.value = sanitized;
    }
    this.sellerForm.controls.phone.setValue(sanitized, { emitEvent: false });
  }

  submitSeller(): void {
    if (this.saving()) {
      return;
    }

    const shopId = this.selectedShopId();
    if (shopId === null) {
      return;
    }

    if (this.sellerForm.invalid) {
      this.sellerForm.markAllAsTouched();
      return;
    }

    const raw = this.sellerForm.getRawValue();
    const phone = (raw.phone ?? '').trim();
    const fullName = (raw.fullName ?? '').trim();
    const email = (raw.email ?? '').trim();
    const password = raw.password ?? '';

    if (!PHONE_PATTERN.test(phone)) {
      this.sellerForm.controls.phone.markAsTouched();
      return;
    }

    if (fullName === '') {
      this.sellerForm.controls.fullName.markAsTouched();
      return;
    }

    if (password.length < 8) {
      this.sellerForm.controls.password.markAsTouched();
      return;
    }

    const input: SellerInput = {
      phone,
      fullName,
      email: email === '' ? null : email,
      password,
    };

    this.saving.set(true);
    this.formError.set(null);

    this.sellersService.createSeller(shopId, input).subscribe({
      next: () => {
        this.saving.set(false);
        this.closeCreate();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.saving.set(false);
        const detail = extractApiError(error);
        this.formError.set(
          detail.trim() === 'Validation failed' ? DEFAULT_CREATE_VALIDATION_ERROR : detail,
        );
      },
    });
  }

  openReset(seller: Seller): void {
    this.closeCreate();
    this.resetTarget.set(seller);
    this.resetError.set(null);
    this.resetSuccess.set(null);
    this.resetForm.reset({ password: '' });
  }

  closeReset(): void {
    this.resetTarget.set(null);
    this.resetError.set(null);
  }

  submitReset(): void {
    if (this.resetting()) {
      return;
    }

    const shopId = this.selectedShopId();
    const target = this.resetTarget();
    if (shopId === null || target === null) {
      return;
    }

    if (this.resetForm.invalid) {
      this.resetForm.markAllAsTouched();
      return;
    }

    const password = this.resetForm.controls.password.value ?? '';
    if (password.length < 8) {
      this.resetForm.controls.password.markAsTouched();
      return;
    }

    this.resetting.set(true);
    this.resetError.set(null);
    this.resetSuccess.set(null);

    this.sellersService.resetSellerPassword(shopId, target.id, password).subscribe({
      next: () => {
        this.resetting.set(false);
        this.resetTarget.set(null);
        this.resetForm.reset({ password: '' });
        this.resetSuccess.set('Contraseña actualizada.');
      },
      error: (error: unknown) => {
        this.resetting.set(false);
        if (apiStatus(error) === 404) {
          this.resetError.set(RESET_NOT_FOUND_ERROR);
          return;
        }
        this.resetError.set(extractApiError(error));
      },
    });
  }

  private resetForShopChange(): void {
    this.sellers.set([]);
    this.error.set(null);
    this.panelOpen.set(false);
    this.saving.set(false);
    this.formError.set(null);
    this.sellerForm.reset({ phone: '', fullName: '', email: '', password: '' });
    this.resetTarget.set(null);
    this.resetting.set(false);
    this.resetError.set(null);
    this.resetSuccess.set(null);
    this.resetForm.reset({ password: '' });
  }
}
