import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface User {
  id: number;
  phone: string;
  superadmin: boolean;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
}

const TOKEN_STORAGE_KEY = 'mitienda.token';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);

  private readonly tokenSignal = signal<string | null>(localStorage.getItem(TOKEN_STORAGE_KEY));

  private readonly userSignal = signal<User | null>(null);

  readonly isAuthenticated = computed(() => this.tokenSignal() !== null);

  readonly currentUser = this.userSignal.asReadonly();

  login(phone: string, password: string): Observable<void> {
    return this.http
      .post<LoginResponse>(`${environment.apiUrl}/api/v1/auth/login`, { phone, password })
      .pipe(
        tap((response) => this.setToken(response.accessToken)),
        map(() => undefined),
      );
  }

  me(): Observable<User> {
    return this.http
      .get<User>(`${environment.apiUrl}/api/v1/me`)
      .pipe(tap((user) => this.userSignal.set(user)));
  }

  getToken(): string | null {
    return this.tokenSignal();
  }

  logout(): void {
    this.tokenSignal.set(null);
    this.userSignal.set(null);
    localStorage.removeItem(TOKEN_STORAGE_KEY);
  }

  private setToken(accessToken: string): void {
    this.tokenSignal.set(accessToken);
    localStorage.setItem(TOKEN_STORAGE_KEY, accessToken);
  }
}
