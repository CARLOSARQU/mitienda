import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { environment } from '../../../environments/environment';
import { Shell } from './shell';

describe('Shell', () => {
  let httpMock: HttpTestingController;
  let fixture: ComponentFixture<Shell>;

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [Shell],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();

    httpMock = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Shell);
    fixture.detectChanges();
  });

  afterEach(() => {
    httpMock.verify();
    localStorage.clear();
  });

  function text(): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  it('shows the superadmin context without shop selector or role chip', () => {
    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/me`)
      .flush({ id: 1, phone: '+51987654321', superadmin: true });
    httpMock.expectOne(`${environment.apiUrl}/api/v1/me/shops`).flush([]);
    fixture.detectChanges();

    expect(text()).toContain('Superadmin');
    expect(text()).toContain('Catálogo maestro');
    expect(text()).toContain('Tiendas');
    expect(text()).not.toContain('Productos');
    expect(text()).not.toContain('Dueño');
    expect(text()).not.toContain('Tu usuario todavía no está asignado');
    expect((fixture.nativeElement as HTMLElement).querySelector('#shop-select')).toBeNull();
  });

  it('shows the shop selector and owner role for a shop owner', () => {
    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/me`)
      .flush({ id: 2, phone: '+51987654320', superadmin: false });
    httpMock
      .expectOne(`${environment.apiUrl}/api/v1/me/shops`)
      .flush([{ shopId: 1, shopName: 'Bodega de Prueba', role: 'OWNER' }]);
    fixture.detectChanges();

    expect(text()).toContain('Bodega de Prueba');
    expect(text()).toContain('Dueño');
    expect(text()).toContain('Productos');
    expect(text()).not.toContain('Superadmin');
    expect(text()).not.toContain('Catálogo maestro');
    expect((fixture.nativeElement as HTMLElement).querySelector('#shop-select')).not.toBeNull();
  });
});
