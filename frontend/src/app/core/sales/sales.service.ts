import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '../../../environments/environment';

export type PaymentType = 'CASH' | 'CREDIT';
export type PaymentMethod = 'CASH' | 'YAPE' | 'PLIN' | 'OTHER';

export interface SaleItemInput {
  productId: number;
  quantity: number;
}

export interface SaleInput {
  paymentType: PaymentType;
  paymentMethod?: PaymentMethod | null;
  customerId?: number | null;
  items: SaleItemInput[];
}

export interface SaleItem {
  productId: number;
  productName: string;
  unitPrice: number;
  quantity: number;
  subtotal: number;
}

export interface Sale {
  id: number;
  total: number;
  paymentType: PaymentType;
  paymentMethod: PaymentMethod | null;
  cashSessionId: number | null;
  createdAt: string;
  items: SaleItem[];
}

export interface SaleHistoryEntry {
  id: number;
  total: number;
  paymentType: PaymentType;
  paymentMethod: PaymentMethod | null;
  cashSessionId: number | null;
  customerId: number | null;
  customerName: string | null;
  soldByFullName: string;
  note: string | null;
  createdAt: string;
  items: SaleItem[];
}

export interface SaleHistoryRange {
  from?: string;
  to?: string;
}

export interface CashSession {
  id: number;
  openingAmount: number;
  openedAt: string;
  expectedAmount: number | null;
  countedAmount: number | null;
  difference: number | null;
  closedAt: string | null;
}

@Injectable({ providedIn: 'root' })
export class SalesService {
  private readonly http = inject(HttpClient);

  createSale(shopId: number, input: SaleInput): Observable<Sale> {
    return this.http.post<Sale>(`${environment.apiUrl}/api/v1/shops/${shopId}/sales`, input);
  }

  listSales(shopId: number, range?: SaleHistoryRange): Observable<SaleHistoryEntry[]> {
    let params = new HttpParams();
    if (range?.from !== undefined) {
      params = params.set('from', range.from);
    }
    if (range?.to !== undefined) {
      params = params.set('to', range.to);
    }
    return this.http.get<SaleHistoryEntry[]>(`${environment.apiUrl}/api/v1/shops/${shopId}/sales`, {
      params,
    });
  }

  getCurrentCashSession(shopId: number): Observable<CashSession | null> {
    return this.http
      .get<CashSession | null>(`${environment.apiUrl}/api/v1/shops/${shopId}/cash-sessions/current`)
      .pipe(map((session) => session ?? null));
  }

  openCashSession(shopId: number, openingAmount: number): Observable<CashSession> {
    return this.http.post<CashSession>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/cash-sessions`,
      { openingAmount },
    );
  }

  closeCashSession(
    shopId: number,
    sessionId: number,
    countedAmount: number,
  ): Observable<CashSession> {
    return this.http.post<CashSession>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/cash-sessions/${sessionId}/close`,
      { countedAmount },
    );
  }
}
