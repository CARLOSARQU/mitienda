import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface AdminShopOwner {
  id: number;
  phone: string;
  fullName: string;
  email: string | null;
}

export interface AdminShop {
  id: number;
  name: string;
  address: string | null;
  phone: string | null;
  usesCashDrawer: boolean;
  active: boolean;
  owners: AdminShopOwner[];
}

export interface AdminShopOwnerInput {
  phone: string;
  fullName: string;
  email?: string | null;
  password: string;
}

export interface AdminShopInput {
  name: string;
  usesCashDrawer: boolean;
  owner: AdminShopOwnerInput;
}

export interface AdminShopUpdateInput {
  name: string;
  address?: string | null;
  phone?: string | null;
  usesCashDrawer: boolean;
}

@Injectable({ providedIn: 'root' })
export class AdminShopsService {
  private readonly http = inject(HttpClient);

  listShops(): Observable<AdminShop[]> {
    return this.http.get<AdminShop[]>(`${environment.apiUrl}/api/v1/admin/shops`);
  }

  createShop(input: AdminShopInput): Observable<AdminShop> {
    return this.http.post<AdminShop>(`${environment.apiUrl}/api/v1/admin/shops`, input);
  }

  updateShop(shopId: number, input: AdminShopUpdateInput): Observable<AdminShop> {
    return this.http.put<AdminShop>(`${environment.apiUrl}/api/v1/admin/shops/${shopId}`, input);
  }

  addOwner(shopId: number, input: AdminShopOwnerInput): Observable<AdminShopOwner> {
    return this.http.post<AdminShopOwner>(
      `${environment.apiUrl}/api/v1/admin/shops/${shopId}/owners`,
      input,
    );
  }

  resetOwnerPassword(shopId: number, userId: number, password: string): Observable<void> {
    return this.http.post<void>(
      `${environment.apiUrl}/api/v1/admin/shops/${shopId}/owners/${userId}/reset-password`,
      { password },
    );
  }
}
