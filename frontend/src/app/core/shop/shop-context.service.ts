import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';

export type ShopRole = 'OWNER' | 'SELLER';

export interface Membership {
  shopId: number;
  shopName: string;
  role: ShopRole;
}

export interface Shop {
  id: number;
  name: string;
  address: string;
  phone: string;
  active: boolean;
  usesCashDrawer: boolean;
}

const SELECTED_SHOP_KEY = 'mitienda.shop';

function readStoredShopId(): number | null {
  const raw = localStorage.getItem(SELECTED_SHOP_KEY);
  if (raw === null || raw.trim() === '') {
    return null;
  }

  const parsed = Number(raw);
  return Number.isFinite(parsed) ? parsed : null;
}

@Injectable({ providedIn: 'root' })
export class ShopContextService {
  private readonly http = inject(HttpClient);

  private readonly membershipsSignal = signal<Membership[]>([]);
  private readonly selectedShopIdSignal = signal<number | null>(readStoredShopId());

  readonly memberships = this.membershipsSignal.asReadonly();
  readonly selectedShopId = this.selectedShopIdSignal.asReadonly();

  readonly selectedMembership = computed<Membership | null>(() => {
    const shopId = this.selectedShopIdSignal();
    if (shopId === null) {
      return null;
    }

    return this.membershipsSignal().find((membership) => membership.shopId === shopId) ?? null;
  });

  loadShops(): Observable<Membership[]> {
    return this.http.get<Membership[]>(`${environment.apiUrl}/api/v1/me/shops`).pipe(
      tap((memberships) => {
        this.membershipsSignal.set(memberships);

        const storedId = this.selectedShopIdSignal();
        const storedIdExists =
          storedId !== null && memberships.some((membership) => membership.shopId === storedId);

        if (storedIdExists) {
          return;
        }

        const firstMembership = memberships[0];
        if (firstMembership) {
          this.select(firstMembership.shopId);
        } else {
          this.selectedShopIdSignal.set(null);
          localStorage.removeItem(SELECTED_SHOP_KEY);
        }
      }),
    );
  }

  select(shopId: number): void {
    this.selectedShopIdSignal.set(shopId);
    localStorage.setItem(SELECTED_SHOP_KEY, String(shopId));
  }

  clear(): void {
    this.membershipsSignal.set([]);
    this.selectedShopIdSignal.set(null);
    localStorage.removeItem(SELECTED_SHOP_KEY);
  }
}
