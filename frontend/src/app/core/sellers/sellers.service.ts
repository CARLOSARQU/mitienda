import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface Seller {
  id: number;
  phone: string;
  fullName: string;
  email: string | null;
  active: boolean;
}

export interface SellerInput {
  phone: string;
  fullName: string;
  email?: string | null;
  password: string;
}

@Injectable({ providedIn: 'root' })
export class SellersService {
  private readonly http = inject(HttpClient);

  listSellers(shopId: number): Observable<Seller[]> {
    return this.http.get<Seller[]>(`${environment.apiUrl}/api/v1/shops/${shopId}/sellers`);
  }

  createSeller(shopId: number, input: SellerInput): Observable<Seller> {
    return this.http.post<Seller>(`${environment.apiUrl}/api/v1/shops/${shopId}/sellers`, input);
  }

  resetSellerPassword(shopId: number, userId: number, password: string): Observable<void> {
    return this.http.post<void>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/sellers/${userId}/reset-password`,
      { password },
    );
  }
}
