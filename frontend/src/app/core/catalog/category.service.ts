import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Category } from './catalog.service';

export type { Category } from './catalog.service';

@Injectable({ providedIn: 'root' })
export class CategoryService {
  private readonly http = inject(HttpClient);

  listCategories(): Observable<Category[]> {
    return this.http.get<Category[]>(`${environment.apiUrl}/api/v1/categories`);
  }

  createCategory(name: string): Observable<Category> {
    return this.http.post<Category>(`${environment.apiUrl}/api/v1/admin/categories`, { name });
  }

  updateCategory(id: number, name: string): Observable<Category> {
    return this.http.put<Category>(`${environment.apiUrl}/api/v1/admin/categories/${id}`, { name });
  }
}
