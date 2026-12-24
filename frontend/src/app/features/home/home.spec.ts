import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { environment } from '../../../environments/environment';
import { Home } from './home';

describe('Home', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<Home>;

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [Home],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  it('shows the superadmin panel with admin links for superadmins', () => {
    fixture = TestBed.createComponent(Home);
    fixture.detectChanges();

    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/me`)
      .flush({ id: 1, phone: '+51987654321', superadmin: true });
    fixture.detectChanges();

    expect(text()).toContain('Panel superadmin');
    expect(text()).not.toContain('Elegí una tienda');
    expect(text()).not.toContain('Bodega de Prueba');

    const links = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('a'));
    expect(links.some((link) => link.getAttribute('routerLink') === '/admin/catalog')).toBe(true);
    expect(links.some((link) => link.getAttribute('routerLink') === '/admin/shops')).toBe(true);
  });

  it('shows the empty shop hint for a user without shops', () => {
    fixture = TestBed.createComponent(Home);
    fixture.detectChanges();

    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/me`)
      .flush({ id: 2, phone: '+51987654320', superadmin: false });
    fixture.detectChanges();

    expect(text()).toContain('Elegí una tienda para empezar.');
  });

  it('loads the selected shop for a shop member', () => {
    localStorage.setItem('mitienda.shop', '5');
    fixture = TestBed.createComponent(Home);
    fixture.detectChanges();

    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/me`)
      .flush({ id: 2, phone: '+51987654320', superadmin: false });
    httpMock.expectOne(`${environment.apiUrl}/api/v1/shops/5`).flush({
      id: 5,
      name: 'Bodega de Prueba',
      address: 'Av. Siempre Viva 123',
      phone: '+51999888777',
      active: true,
      usesCashDrawer: true,
    });
    fixture.detectChanges();

    expect(text()).toContain('Bodega de Prueba');
    expect(text()).toContain('Av. Siempre Viva 123');
  });
});
