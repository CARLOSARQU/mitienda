import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guard';
import { superadminGuard } from './core/auth/superadmin.guard';
import { AdminCategories } from './features/admin-categories/admin-categories';
import { AdminShops } from './features/admin-shops/admin-shops';
import { Bottles } from './features/bottles/bottles';
import { Credit } from './features/credit/credit';
import { Home } from './features/home/home';
import { Login } from './features/login/login';
import { MasterCatalog } from './features/master-catalog/master-catalog';
import { Products } from './features/products/products';
import { SalesHistory } from './features/sales-history/sales-history';
import { Sell } from './features/sell/sell';
import { Sellers } from './features/sellers/sellers';
import { Shell } from './features/shell/shell';

export const routes: Routes = [
  { path: 'login', component: Login },
  {
    path: '',
    component: Shell,
    canActivate: [authGuard],
    children: [
      { path: '', component: Home },
      { path: 'sell', component: Sell },
      { path: 'products', component: Products },
      { path: 'credit', component: Credit },
      { path: 'sales', component: SalesHistory },
      { path: 'bottles', component: Bottles },
      { path: 'sellers', component: Sellers },
      {
        path: 'admin/catalog',
        component: MasterCatalog,
        canActivate: [superadminGuard],
      },
      {
        path: 'admin/shops',
        component: AdminShops,
        canActivate: [superadminGuard],
      },
      {
        path: 'admin/categories',
        component: AdminCategories,
        canActivate: [superadminGuard],
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
