import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface Customer {
  id: number;
  name: string;
  phone: string | null;
  active: boolean;
}

export interface CustomerInput {
  name: string;
  phone?: string | null;
}

export interface CustomerUpdateInput {
  name: string;
  phone: string;
  active: boolean;
}

@Injectable({ providedIn: 'root' })
export class CustomersService {
  private readonly http = inject(HttpClient);

  listCustomers(shopId: number): Observable<Customer[]> {
    return this.http.get<Customer[]>(`${environment.apiUrl}/api/v1/shops/${shopId}/customers`);
  }

  createCustomer(shopId: number, input: CustomerInput): Observable<Customer> {
    return this.http.post<Customer>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/customers`,
      input,
    );
  }

  updateCustomer(
    shopId: number,
    customerId: number,
    input: CustomerUpdateInput,
  ): Observable<Customer> {
    return this.http.put<Customer>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/customers/${customerId}`,
      input,
    );
  }
}
