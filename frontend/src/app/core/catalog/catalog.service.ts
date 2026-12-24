import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export type StockMovementType = 'INITIAL' | 'PURCHASE' | 'ADJUSTMENT';

export type ProductUnit = 'UNIT' | 'KG' | 'G' | 'L' | 'ML';

export interface Category {
  id: number;
  name: string;
}

export interface Product {
  id: number;
  name: string;
  category: Category | null;
  barcode: string | null;
  unit: ProductUnit;
  salePrice: number;
  costPrice: number | null;
  active: boolean;
}

export interface ProductInput {
  name: string;
  categoryId?: number | null;
  barcode?: string | null;
  unit?: ProductUnit;
  salePrice: number;
  costPrice?: number | null;
  active?: boolean;
}

export interface CatalogProduct {
  id: number;
  barcode: string;
  name: string;
  category: Category | null;
}

export interface CatalogProductInput {
  barcode: string;
  name: string;
  categoryId?: number | null;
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

  lookupBarcode(barcode: string): Observable<CatalogProduct> {
    return this.http.get<CatalogProduct>(
      `${environment.apiUrl}/api/v1/catalog/barcodes/${encodeURIComponent(barcode)}`,
    );
  }

  listCatalogProducts(query?: string): Observable<CatalogProduct[]> {
    const trimmed = query?.trim() ?? '';
    const url =
      trimmed === ''
        ? `${environment.apiUrl}/api/v1/admin/catalog-products`
        : `${environment.apiUrl}/api/v1/admin/catalog-products?query=${encodeURIComponent(trimmed)}`;

    return this.http.get<CatalogProduct[]>(url);
  }

  createCatalogProduct(input: CatalogProductInput): Observable<CatalogProduct> {
    return this.http.post<CatalogProduct>(
      `${environment.apiUrl}/api/v1/admin/catalog-products`,
      input,
    );
  }

  updateCatalogProduct(id: number, input: CatalogProductInput): Observable<CatalogProduct> {
    return this.http.put<CatalogProduct>(
      `${environment.apiUrl}/api/v1/admin/catalog-products/${id}`,
      input,
    );
  }
}
