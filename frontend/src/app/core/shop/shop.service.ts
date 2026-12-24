import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Shop } from './shop-context.service';

@Injectable({ providedIn: 'root' })
export class ShopService {
  private readonly http = inject(HttpClient);

  getShop(shopId: number): Observable<Shop> {
    return this.http.get<Shop>(`${environment.apiUrl}/api/v1/shops/${shopId}`);
  }
}
