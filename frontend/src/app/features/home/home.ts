import { HttpClient } from '@angular/common/http';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { catchError, of, switchMap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Shop, ShopContextService } from '../../core/shop/shop-context.service';

@Component({
  selector: 'app-home',
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class Home {
  private readonly http = inject(HttpClient);
  private readonly shopContext = inject(ShopContextService);
  private readonly destroyRef = inject(DestroyRef);

  readonly selectedShopId = this.shopContext.selectedShopId;
  readonly shop = signal<Shop | null>(null);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  constructor() {
    toObservable(this.selectedShopId)
      .pipe(
        switchMap((shopId) => {
          this.error.set(null);
          this.shop.set(null);

          if (shopId === null) {
            this.loading.set(false);
            return of(null);
          }

          this.loading.set(true);
          return this.http.get<Shop>(`${environment.apiUrl}/api/v1/shops/${shopId}`).pipe(
            catchError(() => {
              this.error.set('No se pudo cargar la tienda.');
              return of(null);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((shop) => {
        this.shop.set(shop);
        this.loading.set(false);
      });
  }
}
