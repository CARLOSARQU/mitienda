import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { environment } from '../../../environments/environment';
import { Login } from './login';

describe('Login', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<Login>;
  let router: Router;

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [Login],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture = TestBed.createComponent(Login);
    fixture.detectChanges();
  });

  afterEach(() => {
    httpMock.verify();
    vi.restoreAllMocks();
    localStorage.clear();
  });

  function phoneInput(): HTMLInputElement {
    return (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>('#phone')!;
  }

  function typePhone(value: string): void {
    const input = phoneInput();
    input.value = value;
    input.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  it('keeps only digits and caps the phone at 11 digits', () => {
    typePhone('+51 987 654 321 999');
    expect(phoneInput().value).toBe('+51987654321');
    expect(fixture.componentInstance.form.controls.phone.value).toBe('+51987654321');

    typePhone('9876543219999');
    expect(phoneInput().value).toBe('98765432199');
  });

  it('rejects an invalid phone number without calling the API', () => {
    typePhone('98765');
    fixture.componentInstance.form.controls.password.setValue('secret');
    fixture.componentInstance.submit();
    fixture.detectChanges();

    httpMock.expectNone(`${environment.apiUrl}/api/v1/auth/login`);
    const content = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(content).toContain('Ingresa un número válido');
  });

  it('submits a valid 9-digit phone and password', () => {
    typePhone('987654321');
    fixture.componentInstance.form.controls.password.setValue('secret');
    fixture.componentInstance.submit();

    const request = httpMock.expectOne(`${environment.apiUrl}/api/v1/auth/login`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ phone: '987654321', password: 'secret' });
    request.flush({ accessToken: 'token-123', tokenType: 'Bearer', expiresIn: 3600 });

    expect(localStorage.getItem('mitienda.token')).toBe('token-123');
  });
});
