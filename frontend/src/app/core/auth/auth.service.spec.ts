import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { environment } from '../../../environments/environment';
import { AuthService, LoginResponse, User } from './auth.service';

describe('AuthService', () => {
  let httpMock: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  it('sends credentials on login and stores the token', () => {
    const service = TestBed.inject(AuthService);

    let completed = false;
    service.login('987654321', 'secreto123').subscribe(() => {
      completed = true;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/auth/login`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ phone: '987654321', password: 'secreto123' });
    expect(service.isAuthenticated()).toBe(false);

    const response: LoginResponse = {
      accessToken: 'token-123',
      tokenType: 'Bearer',
      expiresIn: 3600,
    };
    request.flush(response);

    expect(completed).toBe(true);
    expect(service.getToken()).toBe('token-123');
    expect(localStorage.getItem('mitienda.token')).toBe('token-123');
    expect(service.isAuthenticated()).toBe(true);
  });

  it('clears the token on logout', () => {
    localStorage.setItem('mitienda.token', 'token-123');
    const service = TestBed.inject(AuthService);
    expect(service.isAuthenticated()).toBe(true);

    service.logout();

    expect(service.getToken()).toBeNull();
    expect(localStorage.getItem('mitienda.token')).toBeNull();
    expect(service.isAuthenticated()).toBe(false);
  });

  it('tracks the current user from me() and clears it on logout', () => {
    localStorage.setItem('mitienda.token', 'token-123');
    const service = TestBed.inject(AuthService);
    expect(service.currentUser()).toBeNull();

    let received: User | undefined;
    service.me().subscribe((user) => {
      received = user;
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/me`);
    expect(request.request.method).toBe('GET');
    const user: User = { id: 1, phone: '+51987654321', superadmin: true };
    request.flush(user);

    expect(received).toEqual(user);
    expect(service.currentUser()).toEqual(user);

    service.logout();
    expect(service.currentUser()).toBeNull();
  });

  it('keeps the session unauthenticated when login fails with 401', () => {
    const service = TestBed.inject(AuthService);

    let receivedStatus: number | undefined;
    service.login('987654321', 'incorrecta').subscribe({
      error: (error: { status: number }) => {
        receivedStatus = error.status;
      },
    });

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/auth/login`);
    request.flush(
      { title: 'Unauthorized', detail: 'Credenciales inválidas', status: 401 },
      { status: 401, statusText: 'Unauthorized' },
    );

    expect(receivedStatus).toBe(401);
    expect(service.isAuthenticated()).toBe(false);
    expect(service.getToken()).toBeNull();
    expect(localStorage.getItem('mitienda.token')).toBeNull();
  });
});
