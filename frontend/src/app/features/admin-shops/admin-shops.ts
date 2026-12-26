import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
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
  AdminShop,
  AdminShopInput,
  AdminShopOwner,
  AdminShopOwnerInput,
  AdminShopsService,
  AdminShopUpdateInput,
} from '../../core/admin/admin-shops.service';
import { extractApiError } from '../products/products';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_PATTERN = /^(?:\+?51)?9\d{8}$/;
const MAX_PHONE_DIGITS = 11;
const OWNER_NOT_FOUND_ERROR = 'No se encontró el dueño.';
const PASSWORD_UPDATED_MESSAGE = 'Contraseña actualizada.';

function sanitizePhoneInput(raw: string): string {
  const hasPlus = raw.trimStart().startsWith('+');
  const digits = raw.replace(/\D/g, '').slice(0, MAX_PHONE_DIGITS);
  return (hasPlus ? '+' : '') + digits;
}

function validateOptionalEmail(control: AbstractControl): ValidationErrors | null {
  const raw = typeof control.value === 'string' ? control.value.trim() : '';
  if (raw === '') {
    return null;
  }
  return EMAIL_PATTERN.test(raw) ? null : { email: true };
}

function validateOptionalPhone(control: AbstractControl): ValidationErrors | null {
  const raw = typeof control.value === 'string' ? control.value.trim() : '';
  if (raw === '') {
    return null;
  }
  return PHONE_PATTERN.test(raw) ? null : { phone: true };
}

function validateRequiredPhone(control: AbstractControl): ValidationErrors | null {
  const raw = typeof control.value === 'string' ? control.value.trim() : '';
  if (raw === '') {
    return { required: true };
  }
  return PHONE_PATTERN.test(raw) ? null : { phone: true };
}

function apiStatus(error: unknown): number | null {
  const status = (error as { status?: unknown } | null)?.status;
  return typeof status === 'number' ? status : null;
}

interface ResetTarget {
  shop: AdminShop;
  owner: AdminShopOwner;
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

  readonly editingShop = signal<AdminShop | null>(null);
  readonly editPanelOpen = computed(() => this.editingShop() !== null);
  readonly editSaving = signal(false);
  readonly editError = signal<string | null>(null);

  readonly addOwnerShop = signal<AdminShop | null>(null);
  readonly addOwnerSaving = signal(false);
  readonly addOwnerError = signal<string | null>(null);

  readonly resetTarget = signal<ResetTarget | null>(null);
  readonly resetSaving = signal(false);
  readonly resetError = signal<string | null>(null);
  readonly resetSuccess = signal<string | null>(null);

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

  readonly editForm = this.fb.group({
    name: ['', [Validators.required, Validators.pattern(/\S/)]],
    address: [''],
    phone: ['', [validateOptionalPhone]],
    usesCashDrawer: [true],
  });

  readonly addOwnerForm = this.fb.group({
    phone: ['', [validateRequiredPhone]],
    fullName: ['', [Validators.required, Validators.pattern(/\S/)]],
    email: ['', [validateOptionalEmail]],
    password: ['', [Validators.required, Validators.minLength(8)]],
  });

  readonly resetPasswordForm = this.fb.group({
    password: ['', [Validators.required, Validators.minLength(8)]],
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

    this.closeAllPanels();
    this.resetSuccess.set(null);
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

  openEdit(shop: AdminShop): void {
    this.closeAllPanels();
    this.resetSuccess.set(null);
    this.editingShop.set(shop);
    this.editError.set(null);
    this.editForm.reset({
      name: shop.name,
      address: shop.address ?? '',
      phone: shop.phone ?? '',
      usesCashDrawer: shop.usesCashDrawer,
    });
  }

  closeEdit(): void {
    this.editingShop.set(null);
    this.editError.set(null);
  }

  onEditPhoneInput(event: Event): void {
    this.applyPhoneSanitization(event, this.editForm.controls.phone);
  }

  submitEdit(): void {
    if (this.editSaving()) {
      return;
    }

    const shop = this.editingShop();
    if (shop === null) {
      return;
    }

    if (this.editForm.invalid) {
      this.editForm.markAllAsTouched();
      return;
    }

    const raw = this.editForm.getRawValue();
    const name = (raw.name ?? '').trim();
    if (name === '') {
      this.editForm.controls.name.markAsTouched();
      return;
    }

    const address = (raw.address ?? '').trim();
    const phone = (raw.phone ?? '').trim();
    if (phone !== '' && !PHONE_PATTERN.test(phone)) {
      this.editForm.controls.phone.markAsTouched();
      return;
    }

    const input: AdminShopUpdateInput = {
      name,
      address: address === '' ? null : address,
      phone: phone === '' ? null : phone,
      usesCashDrawer: raw.usesCashDrawer ?? shop.usesCashDrawer,
    };

    this.editSaving.set(true);
    this.editError.set(null);

    this.adminShops.updateShop(shop.id, input).subscribe({
      next: () => {
        this.editSaving.set(false);
        this.closeEdit();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.editSaving.set(false);
        this.editError.set(extractApiError(error));
      },
    });
  }

  openAddOwner(shop: AdminShop): void {
    this.closeAllPanels();
    this.resetSuccess.set(null);
    this.addOwnerShop.set(shop);
    this.addOwnerError.set(null);
    this.addOwnerForm.reset({ phone: '', fullName: '', email: '', password: '' });
  }

  closeAddOwner(): void {
    this.addOwnerShop.set(null);
    this.addOwnerError.set(null);
  }

  onAddOwnerPhoneInput(event: Event): void {
    this.applyPhoneSanitization(event, this.addOwnerForm.controls.phone);
  }

  submitAddOwner(): void {
    if (this.addOwnerSaving()) {
      return;
    }

    const shop = this.addOwnerShop();
    if (shop === null) {
      return;
    }

    if (this.addOwnerForm.invalid) {
      this.addOwnerForm.markAllAsTouched();
      return;
    }

    const raw = this.addOwnerForm.getRawValue();
    const phone = (raw.phone ?? '').trim();
    const fullName = (raw.fullName ?? '').trim();
    const email = (raw.email ?? '').trim();
    const password = raw.password ?? '';

    if (!PHONE_PATTERN.test(phone)) {
      this.addOwnerForm.controls.phone.markAsTouched();
      return;
    }

    if (fullName === '') {
      this.addOwnerForm.controls.fullName.markAsTouched();
      return;
    }

    if (email !== '' && !EMAIL_PATTERN.test(email)) {
      this.addOwnerForm.controls.email.markAsTouched();
      return;
    }

    if (password.length < 8) {
      this.addOwnerForm.controls.password.markAsTouched();
      return;
    }

    const input: AdminShopOwnerInput = {
      phone,
      fullName,
      email: email === '' ? null : email,
      password,
    };

    this.addOwnerSaving.set(true);
    this.addOwnerError.set(null);

    this.adminShops.addOwner(shop.id, input).subscribe({
      next: () => {
        this.addOwnerSaving.set(false);
        this.closeAddOwner();
        this.reloadTrigger.next();
      },
      error: (error: unknown) => {
        this.addOwnerSaving.set(false);
        this.addOwnerError.set(extractApiError(error));
      },
    });
  }

  openReset(shop: AdminShop, owner: AdminShopOwner): void {
    this.closeAllPanels();
    this.resetSuccess.set(null);
    this.resetTarget.set({ shop, owner });
    this.resetError.set(null);
    this.resetPasswordForm.reset({ password: '' });
  }

  closeReset(): void {
    this.resetTarget.set(null);
    this.resetError.set(null);
  }

  submitReset(): void {
    if (this.resetSaving()) {
      return;
    }

    const target = this.resetTarget();
    if (target === null) {
      return;
    }

    if (this.resetPasswordForm.invalid) {
      this.resetPasswordForm.markAllAsTouched();
      return;
    }

    const password = this.resetPasswordForm.controls.password.value ?? '';
    if (password.length < 8) {
      this.resetPasswordForm.controls.password.markAsTouched();
      return;
    }

    this.resetSaving.set(true);
    this.resetError.set(null);
    this.resetSuccess.set(null);

    this.adminShops.resetOwnerPassword(target.shop.id, target.owner.id, password).subscribe({
      next: () => {
        this.resetSaving.set(false);
        this.closeReset();
        this.resetSuccess.set(PASSWORD_UPDATED_MESSAGE);
      },
      error: (error: unknown) => {
        this.resetSaving.set(false);
        if (apiStatus(error) === 404) {
          this.resetError.set(OWNER_NOT_FOUND_ERROR);
          return;
        }
        this.resetError.set(extractApiError(error));
      },
    });
  }

  private closeAllPanels(): void {
    this.closePanel();
    this.closeEdit();
    this.closeAddOwner();
    this.closeReset();
  }

  private applyPhoneSanitization(event: Event, control: AbstractControl): void {
    const input = event.target as HTMLInputElement;
    const sanitized = sanitizePhoneInput(input.value);
    if (input.value !== sanitized) {
      input.value = sanitized;
    }
    control.setValue(sanitized, { emitEvent: false });
  }

  private resetForm(): void {
    this.shopForm.reset({
      name: '',
      usesCashDrawer: true,
      owner: { phone: '', fullName: '', email: '', password: '' },
    });
  }
}
