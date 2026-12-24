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

@Injectable({ providedIn: 'root' })
export class AdminShopsService {
  private readonly http = inject(HttpClient);

  listShops(): Observable<AdminShop[]> {
    return this.http.get<AdminShop[]>(`${environment.apiUrl}/api/v1/admin/shops`);
  }

  createShop(input: AdminShopInput): Observable<AdminShop> {
    return this.http.post<AdminShop>(`${environment.apiUrl}/api/v1/admin/shops`, input);
  }
}
