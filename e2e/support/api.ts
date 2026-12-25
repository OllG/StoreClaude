import { APIRequestContext, request } from '@playwright/test';
import { ACCOUNTS, Role } from './accounts';

export const uid = () => `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 7)}`;

/** Thin typed-ish wrapper over the REST API with a bearer token. */
export class Api {
  constructor(public ctx: APIRequestContext, public token?: string) {}

  static async anonymous(baseURL: string) {
    return new Api(await request.newContext({ baseURL }));
  }
  static async login(baseURL: string, email: string, password: string) {
    const ctx = await request.newContext({ baseURL });
    const r = await ctx.post('/api/auth/login', { data: { email, password } });
    if (!r.ok()) throw new Error(`login ${email}: ${r.status()}`);
    const { token } = await r.json();
    return new Api(await request.newContext({ baseURL, extraHTTPHeaders: { Authorization: `Bearer ${token}` } }), token);
  }
  static as(baseURL: string, role: Role) {
    return Api.login(baseURL, ACCOUNTS[role].email, ACCOUNTS[role].password);
  }

  private async json<T = any>(p: Promise<any>, what: string): Promise<T> {
    const r = await p;
    if (!r.ok()) throw new Error(`${what}: ${r.status()} ${await r.text()}`);
    return r.status() === 204 ? (undefined as T) : r.json();
  }
  get<T = any>(url: string) { return this.json<T>(this.ctx.get(url), `GET ${url}`); }
  post<T = any>(url: string, data?: unknown) { return this.json<T>(this.ctx.post(url, { data }), `POST ${url}`); }
  patch<T = any>(url: string, data?: unknown) { return this.json<T>(this.ctx.patch(url, { data }), `PATCH ${url}`); }
  /** Raw status for negative checks. */
  async status(url: string) { return (await this.ctx.get(url)).status(); }
  dispose() { return this.ctx.dispose(); }
}

export interface ProductSpec { name?: string; price?: number; cost?: number; stock?: number; threshold?: number }

export async function createProduct(manager: Api, spec: ProductSpec = {}) {
  const name = spec.name ?? `E2E Item ${uid()}`;
  return manager.post('/api/admin/products', {
    name, description: 'Created by the e2e suite', category: 'E2E',
    regularPrice: spec.price ?? 50, costPrice: spec.cost ?? 20, stock: spec.stock ?? 10,
    lowStockThreshold: spec.threshold ?? 5,
  });
}

/** Current stock as the public API reports it (not for INACTIVE products, which are 404). */
export async function stockOf(api: Api, id: number): Promise<number> {
  return (await api.get(`/api/products/${id}`)).stock;
}

export interface OrderSpec {
  items: { productId: number; quantity: number }[];
  email?: string; method?: 'COURIER' | 'PARCEL_LOCKER' | 'STORE_PICKUP'; locker?: string;
}
export async function placeOrder(api: Api, spec: OrderSpec) {
  const method = spec.method ?? 'COURIER';
  return api.post('/api/orders', {
    items: spec.items,
    contact: { firstName: 'Test', lastName: 'Buyer', email: spec.email ?? `buyer-${uid()}@example.com`, phone: '500100200' },
    shipmentMethod: method,
    paymentMethod: 'BANK_TRANSFER',
    parcelLockerCode: method === 'PARCEL_LOCKER' ? spec.locker ?? 'WAW01A' : undefined,
    address: method === 'COURIER' ? { street: 'Testowa 1', city: 'Warszawa', postalCode: '00-001', country: 'Poland' } : undefined,
  });
}

export const markPaid = (emp: Api, id: number) => emp.post(`/api/admin/orders/${id}/mark-paid`, {});
export const setStatus = (emp: Api, id: number, status: string) => emp.patch(`/api/admin/orders/${id}/status`, { status });
export const setShipment = (emp: Api, id: number) =>
  emp.patch(`/api/admin/orders/${id}/shipment`, { carrier: 'DPD', trackingNumber: `TRK-${uid()}` });

/** Drives an order through the admin API up to the wanted status. */
export async function advanceOrder(emp: Api, id: number, target: 'IN_REALIZATION' | 'AWAITING_COURIER' | 'SHIPPED') {
  await markPaid(emp, id);
  if (target === 'IN_REALIZATION') return;
  await setStatus(emp, id, 'AWAITING_COURIER');
  if (target === 'AWAITING_COURIER') return;
  await setShipment(emp, id);
  await setStatus(emp, id, 'SHIPPED');
}

/** Meets the customer rules: 8 characters, both cases, a digit. */
export const PASSWORD = 'E2e-Passw0rd';

/** Registers a fresh customer through the API; returns an Api authenticated as them plus credentials. */
export async function registerCustomer(baseURL: string) {
  const email = `cust-${uid()}@example.com`;
  const anon = await request.newContext({ baseURL });
  const r = await anon.post('/api/auth/register', {
    data: { firstName: 'Cora', lastName: 'Customer', email, phone: '500600700', password: PASSWORD },
  });
  if (!r.ok()) throw new Error(`register: ${r.status()} ${await r.text()}`);
  const { token } = await r.json();
  await anon.dispose();
  const api = new Api(await request.newContext({ baseURL, extraHTTPHeaders: { Authorization: `Bearer ${token}` } }), token);
  return { email, password: PASSWORD, api };
}
