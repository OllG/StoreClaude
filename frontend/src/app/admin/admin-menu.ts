import { Role } from '../core/models';
import { ROLE_RANK } from '../core/auth.service';

export interface AdminMenuItem {
  path: string;
  label: string;
  icon: string;
  testid: string;
  min: Role;
}

export const ADMIN_MENU: AdminMenuItem[] = [
  { path: 'orders', label: 'Orders', icon: 'receipt_long', testid: 'admin-menu-orders', min: 'EMPLOYEE' },
  { path: 'customers', label: 'Customers', icon: 'people', testid: 'admin-menu-customers', min: 'EMPLOYEE' },
  { path: 'restock', label: 'Restock', icon: 'inventory', testid: 'admin-menu-restock', min: 'EMPLOYEE' },
  { path: 'products', label: 'Products', icon: 'category', testid: 'admin-menu-products', min: 'MANAGER' },
  { path: 'categories', label: 'Categories', icon: 'label', testid: 'admin-menu-categories', min: 'MANAGER' },
  { path: 'discounts', label: 'Discounts', icon: 'sell', testid: 'admin-menu-discounts', min: 'MANAGER' },
  { path: 'stats', label: 'Stats', icon: 'bar_chart', testid: 'admin-menu-stats', min: 'MANAGER' },
  { path: 'users', label: 'Users & roles', icon: 'admin_panel_settings', testid: 'admin-menu-users', min: 'ADMIN' },
  { path: 'limits', label: 'Order limits', icon: 'tune', testid: 'admin-menu-limits', min: 'ADMIN' },
];

export function menuFor(role: Role | null): AdminMenuItem[] {
  if (!role) return [];
  return ADMIN_MENU.filter((m) => ROLE_RANK[role] >= ROLE_RANK[m.min]);
}
