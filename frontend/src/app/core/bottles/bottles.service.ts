import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export type BottleMovementType = 'OUT' | 'RETURNED';

export interface BottleBalance {
  customerId: number;
  bottlesHeld: number;
  depositHeld: number;
}

export interface BottleMovement {
  id: number;
  movementType: BottleMovementType;
  bottleQty: number;
  depositAmount: number;
  note: string | null;
  createdAt: string;
}

export interface BottleMovementInput {
  movementType: BottleMovementType;
  bottleQty: number;
  depositAmount?: number | null;
  note?: string | null;
}

@Injectable({ providedIn: 'root' })
export class BottlesService {
  private readonly http = inject(HttpClient);

  getBalance(shopId: number, customerId: number): Observable<BottleBalance> {
    return this.http.get<BottleBalance>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/customers/${customerId}/bottles`,
    );
  }

  listMovements(shopId: number, customerId: number): Observable<BottleMovement[]> {
    return this.http.get<BottleMovement[]>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/customers/${customerId}/bottle-movements`,
    );
  }

  registerMovement(
    shopId: number,
    customerId: number,
    input: BottleMovementInput,
  ): Observable<BottleMovement> {
    const note = typeof input.note === 'string' ? input.note.trim() : '';
    const body: {
      movementType: BottleMovementType;
      bottleQty: number;
      depositAmount: number;
      note?: string;
    } = {
      movementType: input.movementType,
      bottleQty: input.bottleQty,
      depositAmount: input.depositAmount ?? 0,
    };

    if (note !== '') {
      body.note = note;
    }

    return this.http.post<BottleMovement>(
      `${environment.apiUrl}/api/v1/shops/${shopId}/customers/${customerId}/bottle-movements`,
      body,
    );
  }
}
