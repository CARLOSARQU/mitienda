import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule],
  templateUrl: './login.html',
  styleUrl: './login.scss',
})
export class Login {
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly form = this.fb.group({
    phone: ['', Validators.required],
    password: ['', Validators.required],
  });

  readonly _submitting = signal(false);
  readonly errorMessage = signal<string | null>(null);

  submit(): void {
    if (this._submitting()) {
      return;
    }

    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this._submitting.set(true);
    this.errorMessage.set(null);

    const { phone, password } = this.form.getRawValue();

    this.auth.login(phone.trim(), password).subscribe({
      next: () => {
        this._submitting.set(false);
        void this.router.navigate(['/']);
      },
      error: (error: HttpErrorResponse) => {
        this._submitting.set(false);
        this.errorMessage.set(this.messageFor(error.status));
      },
    });
  }

  private messageFor(status: number): string {
    switch (status) {
      case 401:
        return 'Teléfono o contraseña incorrectos';
      case 400:
        return 'Revisá el número de teléfono';
      default:
        return 'No se pudo iniciar sesión. Intentá de nuevo.';
    }
  }
}
