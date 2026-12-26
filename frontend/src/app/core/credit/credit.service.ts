import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { PaymentMethod } from '../sales/sales.service';

export type CreditMovementType = 'CHARGE' | 'PAYMENT';

export interface CreditMovement {
  id: number;
  movementType: CreditMovementType;
  amount: number;
  paymentMethod: PaymentMethod | null;
  saleId: number | null;
  note: string | null;
  createdAt: string;
}

export interface CustomerDebt {
  customerId: number;
  balance: number;
}

export interface PaymentInput {
  amount: number;
  paymentMethod: PaymentMethod;
  note?: string | null;
}

@Injectable({ providedIn: 'root' })
export class CreditService {
  private readonly http = inject(HttpClient);

  getDebt(shopId: number, customerId: number): Observable<CustomerDebt> {
    return this.http.get<CustomerDebt>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/customers/${customerId}/debt`,
    );
  }

  listMovements(shopId: number, customerId: number): Observable<CreditMovement[]> {
    return this.http.get<CreditMovement[]>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/customers/${customerId}/movements`,
    );
  }

  registerPayment(
    shopId: number,
    customerId: number,
    input: PaymentInput,
  ): Observable<CreditMovement> {
    const note = typeof input.note === 'string' ? input.note.trim() : '';
    const body: { amount: number; paymentMethod: PaymentMethod; note?: string } = {
      amount: input.amount,
      paymentMethod: input.paymentMethod,
    };

    if (note !== '') {
      body.note = note;
    }

    return this.http.post<CreditMovement>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/customers/${customerId}/payments`,
      body,
    );
  }
}
