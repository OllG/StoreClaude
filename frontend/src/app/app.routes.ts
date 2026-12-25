import { Routes } from '@angular/router';
import { authGuard, loggedInGuard, roleGuard } from './core/role.guard';


export const routes: Routes = [
  { path: '', title: 'Store', loadComponent: () => import('./shop/home').then((m) => m.Home) },
  { path: 'products', title: 'Products', loadComponent: () => import('./shop/product-list').then((m) => m.ProductList) },
  { path: 'products/:id', title: 'Product', loadComponent: () => import('./shop/product-detail').then((m) => m.ProductDetail) },
  { path: 'cart', title: 'Cart', loadComponent: () => import('./shop/cart').then((m) => m.CartPage) },
  { path: 'checkout', title: 'Checkout', loadComponent: () => import('./shop/checkout').then((m) => m.Checkout) },
  { path: 'order-confirmation/:number', title: 'Order placed', loadComponent: () => import('./shop/order-confirmation').then((m) => m.OrderConfirmation) },
  { path: 'track', title: 'Track order', loadComponent: () => import('./shop/track').then((m) => m.TrackOrder) },
  { path: 'login', title: 'Log in', loadComponent: () => import('./shop/login').then((m) => m.Login) },
  { path: 'register', title: 'Register', loadComponent: () => import('./shop/register').then((m) => m.Register) },
  { path: 'confirm-email', title: 'Confirm your email', loadComponent: () => import('./shop/email-links').then((m) => m.ConfirmEmail) },
  { path: 'forgot-password', title: 'Forgot password', loadComponent: () => import('./shop/email-links').then((m) => m.ForgotPassword) },
  { path: 'reset-password', title: 'New password', loadComponent: () => import('./shop/email-links').then((m) => m.ResetPassword) },
  { path: 'account', title: 'My account', canActivate: [authGuard], loadComponent: () => import('./shop/account').then((m) => m.Account) },
  { path: 'change-password', title: 'Change password', canActivate: [loggedInGuard], loadComponent: () => import('./shop/change-password').then((m) => m.ChangePassword) },
  { path: 'my-orders', title: 'My orders', canActivate: [authGuard], loadComponent: () => import('./shop/my-orders').then((m) => m.MyOrders) },
  {
    path: 'admin',
    canActivate: [roleGuard('EMPLOYEE')],
    loadChildren: () => import('./admin/admin.routes').then((m) => m.ADMIN_ROUTES),
  },
  { path: '**', redirectTo: '' },
];
