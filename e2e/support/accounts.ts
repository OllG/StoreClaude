export const ACCOUNTS = {
  admin: { email: 'owner@store.local', password: 'owner123' },
  manager: { email: 'manager@store.local', password: 'manager123' },
  employee: { email: 'anna.employee@store.local', password: 'anna123' },
  customer: { email: 'katarzyna.wisniewska@example.com', password: 'katarzyna123' },
} as const;
export type Role = keyof typeof ACCOUNTS;
