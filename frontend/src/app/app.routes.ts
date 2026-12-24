import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { superadminGuard } from './core/auth/superadmin.guard';
import { Home } from './features/home/home';
import { Login } from './features/login/login';
import { MasterCatalog } from './features/master-catalog/master-catalog';
import { Products } from './features/products/products';
import { Shell } from './features/shell/shell';

export const routes: Routes = [
  { path: 'login', component: Login },
  {
    path: '',
    component: Shell,
    canActivate: [authGuard],
    children: [
      { path: '', component: Home },
      { path: 'products', component: Products },
      {
        path: 'admin/catalog',
        component: MasterCatalog,
        canActivate: [superadminGuard],
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
