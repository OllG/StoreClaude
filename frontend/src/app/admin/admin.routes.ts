import { Routes } from '@angular/router';
import { provideCharts, withDefaultRegisterables } from 'ng2-charts';
import { roleGuard } from '../core/role.guard';
import { AdminLayout } from './admin-layout';

export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    component: AdminLayout,
    providers: [provideCharts(withDefaultRegisterables())],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'orders' },
      { path: 'orders', title: 'Orders', loadComponent: () => import('./orders-list').then((m) => m.OrdersList) },
      { path: 'orders/:id', title: 'Order', loadComponent: () => import('./order-detail').then((m) => m.OrderDetail) },
      { path: 'customers', title: 'Customers', loadComponent: () => import('./customers').then((m) => m.Customers) },
      { path: 'customers/:id', title: 'Customer', loadComponent: () => import('./customer-detail').then((m) => m.CustomerDetail) },
      { path: 'restock', title: 'Restock', loadComponent: () => import('./restock').then((m) => m.Restock) },
      { path: 'products', title: 'Products', canActivate: [roleGuard('MANAGER')], loadComponent: () => import('./products').then((m) => m.Products) },
      { path: 'categories', title: 'Categories', canActivate: [roleGuard('MANAGER')], loadComponent: () => import('./categories').then((m) => m.Categories) },
      { path: 'discounts', title: 'Discounts', canActivate: [roleGuard('MANAGER')], loadComponent: () => import('./discounts').then((m) => m.Discounts) },
      { path: 'stats', title: 'Stats', canActivate: [roleGuard('MANAGER')], loadComponent: () => import('./stats').then((m) => m.Stats) },
      { path: 'limits', title: 'Order limits', canActivate: [roleGuard('ADMIN')], loadComponent: () => import('./order-limits').then((m) => m.OrderLimitsPage) },
      { path: 'users', title: 'Users & roles', canActivate: [roleGuard('ADMIN')], loadComponent: () => import('./users').then((m) => m.Users) },
    ],
  },
];
