import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export type StockMovementType = 'INITIAL' | 'PURCHASE' | 'ADJUSTMENT';

export interface Product {
  id: number;
  name: string;
  category: string | null;
  salePrice: number;
  costPrice: number | null;
  active: boolean;
}

export interface ProductInput {
  name: string;
  category?: string | null;
  salePrice: number;
  costPrice?: number | null;
  active?: boolean;
}

export interface StockMovementInput {
  movementType: StockMovementType;
  quantity: number;
  note?: string;
}

export interface StockMovement {
  id: number;
  movementType: StockMovementType;
  quantity: number;
  note: string | null;
  createdAt: string;
}

export interface StockBalance {
  productId: number;
  balance: number;
}

@Injectable({ providedIn: 'root' })
export class CatalogService {
  private readonly http = inject(HttpClient);

  listProducts(shopId: number): Observable<Product[]> {
    return this.http.get<Product[]>(`${environment.apiUrl}/api/v1/shops/${shopId}/products`);
  }

  createProduct(shopId: number, input: ProductInput): Observable<Product> {
    return this.http.post<Product>(`${environment.apiUrl}/api/v1/shops/${shopId}/products`, input);
  }

  updateProduct(shopId: number, productId: number, input: ProductInput): Observable<Product> {
    return this.http.put<Product>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/products/${productId}`,
      input,
    );
  }

  registerMovement(
    shopId: number,
    productId: number,
    input: StockMovementInput,
  ): Observable<StockMovement> {
    return this.http.post<StockMovement>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/products/${productId}/stock-movements`,
      input,
    );
  }

  getStock(shopId: number, productId: number): Observable<StockBalance> {
    return this.http.get<StockBalance>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/products/${productId}/stock`,
    );
  }
}
