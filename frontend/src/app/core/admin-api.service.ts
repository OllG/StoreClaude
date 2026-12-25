import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from './api';
import {
  AddressDto,
  AddressInput,
  AddressRequest,
  AdminProductDto,
  CategoryDto,
  ContactDto,
  DiscountDto,
  DiscountRequest,
  Granularity,
  OrderDto,
  OrderGroup,
  OrderLimits,
  OrderStatus,
  OrderSummaryDto,
  Page,
  ProductRequest,
  ProductStatus,
  Role,
  StatsDto,
  UserDetailDto,
  UserDto,
} from './models';

export interface CreateEmployeeRequest {
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
  password: string;
  role: 'EMPLOYEE' | 'MANAGER' | 'ADMIN';
}

export function toParams(q: object): HttpParams {
  let p = new HttpParams();
  for (const [k, v] of Object.entries(q)) {
    if (v !== undefined && v !== null && v !== '') p = p.set(k, String(v));
  }
  return p;
}

/** Employee+, Manager+ and Admin endpoints. Calls that show errors inline pass `silent` (X-Silent header). */
@Injectable({ providedIn: 'root' })
export class AdminApi {
  private readonly http = inject(HttpClient);
  private readonly u = (p: string) => `${API_BASE_URL}/admin${p}`;
  private readonly silent = { headers: new HttpHeaders({ 'X-Silent': '1' }) };

  // Settings (admin)
  orderLimits() {
    return this.http.get<OrderLimits>(this.u('/settings/order-limits'));
  }
  setOrderLimits(limits: OrderLimits) {
    return this.http.put<OrderLimits>(this.u('/settings/order-limits'), limits);
  }

  // Orders
  orders(q: { group?: OrderGroup | ''; status?: OrderStatus | ''; q?: string; page?: number; size?: number }) {
    return this.http.get<Page<OrderSummaryDto>>(this.u('/orders'), { params: toParams(q) });
  }
  order(id: number) {
    return this.http.get<OrderDto>(this.u(`/orders/${id}`));
  }
  markPaid(id: number, note?: string) {
    return this.http.post<OrderDto>(this.u(`/orders/${id}/mark-paid`), { note });
  }
  setStatus(id: number, status: OrderStatus, note?: string) {
    return this.http.patch<OrderDto>(this.u(`/orders/${id}/status`), { status, note });
  }
  setShipment(id: number, carrier: string, trackingNumber: string) {
    return this.http.patch<OrderDto>(this.u(`/orders/${id}/shipment`), { carrier, trackingNumber });
  }
  setOrderContact(id: number, body: { contact: ContactDto; address?: AddressInput | null; parcelLockerCode?: string | null }) {
    return this.http.patch<OrderDto>(this.u(`/orders/${id}/contact`), body);
  }
  cancel(id: number, reason: string) {
    return this.http.post<OrderDto>(this.u(`/orders/${id}/cancel`), { reason });
  }
  setReturnShipment(id: number, returnTrackingNumber: string) {
    return this.http.patch<OrderDto>(this.u(`/orders/${id}/return-shipment`), { returnTrackingNumber });
  }
  returnReceived(id: number, items: { orderItemId: number; restockQuantity: number }[], note?: string) {
    return this.http.post<OrderDto>(this.u(`/orders/${id}/return-received`), { items, note });
  }
  refund(id: number, reference: string, amount?: number | null) {
    return this.http.post<OrderDto>(this.u(`/orders/${id}/refund`), { amount: amount ?? undefined, reference });
  }

  // Users
  users(q: { q?: string; role?: Role | ''; page?: number; size?: number }) {
    return this.http.get<Page<UserDto>>(this.u('/users'), { params: toParams(q) });
  }
  user(id: number) {
    return this.http.get<UserDetailDto>(this.u(`/users/${id}`));
  }
  updateUserContact(id: number, body: { email?: string; phone?: string }) {
    return this.http.patch<UserDto>(this.u(`/users/${id}/contact`), body, this.silent);
  }
  userAddresses(id: number) {
    return this.http.get<AddressDto[]>(this.u(`/users/${id}/addresses`));
  }
  addUserAddress(id: number, a: AddressRequest) {
    return this.http.post<AddressDto>(this.u(`/users/${id}/addresses`), a);
  }
  updateUserAddress(id: number, addressId: number, a: AddressRequest) {
    return this.http.put<AddressDto>(this.u(`/users/${id}/addresses/${addressId}`), a);
  }
  deleteUserAddress(id: number, addressId: number) {
    return this.http.delete<void>(this.u(`/users/${id}/addresses/${addressId}`));
  }

  // Products
  categories() {
    return this.http.get<CategoryDto[]>(this.u('/categories'));
  }
  createCategory(name: string) {
    return this.http.post<CategoryDto>(this.u('/categories'), { name });
  }
  renameCategory(id: number, name: string) {
    return this.http.put<CategoryDto>(this.u(`/categories/${id}`), { name });
  }
  deleteCategory(id: number) {
    return this.http.delete<void>(this.u(`/categories/${id}`));
  }
  products(q: { q?: string; status?: ProductStatus | ''; page?: number; size?: number }) {
    return this.http.get<Page<AdminProductDto>>(this.u('/products'), { params: toParams(q) });
  }
  restock(id: number, quantity: number, note?: string) {
    return this.http.post<AdminProductDto>(this.u(`/products/${id}/restock`), { quantity, note });
  }
  createProduct(req: ProductRequest) {
    return this.http.post<AdminProductDto>(this.u('/products'), req);
  }
  updateProduct(id: number, req: Omit<ProductRequest, 'stock'>) {
    return this.http.put<AdminProductDto>(this.u(`/products/${id}`), req);
  }
  setProductStatus(id: number, status: ProductStatus) {
    return this.http.patch<AdminProductDto>(this.u(`/products/${id}/status`), { status });
  }
  setProductPrice(id: number, regularPrice: number) {
    return this.http.patch<AdminProductDto>(this.u(`/products/${id}/price`), { regularPrice });
  }

  // Discounts
  discounts(q: { productId?: number; activeOnly?: boolean } = {}) {
    return this.http.get<DiscountDto[]>(this.u('/discounts'), { params: toParams(q) });
  }
  createDiscount(req: DiscountRequest) {
    return this.http.post<DiscountDto>(this.u('/discounts'), req, this.silent);
  }
  updateDiscount(id: number, req: DiscountRequest) {
    return this.http.put<DiscountDto>(this.u(`/discounts/${id}`), req, this.silent);
  }
  deleteDiscount(id: number) {
    return this.http.delete<void>(this.u(`/discounts/${id}`));
  }

  // Stats
  stats(granularity: Granularity, from: string, to: string) {
    return this.http.get<StatsDto>(this.u('/stats'), { params: { granularity, from, to } });
  }

  // Admin
  createEmployee(req: CreateEmployeeRequest) {
    return this.http.post<UserDto>(this.u('/employees'), req, this.silent);
  }
  setRole(id: number, role: Role) {
    return this.http.patch<UserDto>(this.u(`/users/${id}/role`), { role });
  }
  /** Sets a temporary password; the user must change it at the next login. */
  resetPassword(id: number, password: string) {
    return this.http.post<UserDto>(this.u(`/users/${id}/reset-password`), { password }, this.silent);
  }
  setActive(id: number, active: boolean) {
    return this.http.patch<UserDto>(this.u(`/users/${id}/active`), { active });
  }
}
