import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { shareReplay } from 'rxjs';
import { API_BASE_URL } from './api';
import {
  AddressDto,
  AddressRequest,
  CartLine,
  CreateOrderRequest,
  HomeDto,
  OrderDto,
  Page,
  ProductDto,
  ShipmentMethod,
  TrackingDto,
  UserDto,
} from './models';

export interface ProductQuery {
  q?: string;
  category?: string;
  sort?: string;
  page?: number;
  size?: number;
}

/** Public + customer endpoints. */
@Injectable({ providedIn: 'root' })
export class ShopApi {
  private readonly http = inject(HttpClient);
  private readonly u = (p: string) => `${API_BASE_URL}${p}`;

  home() {
    return this.http.get<HomeDto>(this.u('/home'));
  }
  products(query: ProductQuery) {
    let params = new HttpParams();
    for (const [k, v] of Object.entries(query)) {
      if (v !== undefined && v !== null && v !== '') params = params.set(k, String(v));
    }
    return this.http.get<Page<ProductDto>>(this.u('/products'), { params });
  }
  categories() {
    return this.http.get<string[]>(this.u('/products/categories'));
  }
  product(id: number, silent = false) {
    const headers: Record<string, string> = silent ? { 'X-Silent': '1' } : {};
    return this.http.get<ProductDto>(this.u(`/products/${id}`), { headers });
  }
  cart() {
    return this.http.get<CartLine[]>(this.u('/me/cart'));
  }
  saveCart(items: { productId: number; quantity: number }[]) {
    return this.http.put<void>(this.u('/me/cart'), { items });
  }
  createOrder(req: CreateOrderRequest) {
    return this.http.post<OrderDto>(this.u('/orders'), req, { headers: { 'X-Silent': '1' } });
  }
  track(number: string, email: string) {
    return this.http.post<TrackingDto>(this.u('/orders/track'), { number, email }, { headers: { 'X-Silent': '1' } });
  }
  cancelAsGuest(number: string, email: string) {
    return this.http.post<TrackingDto>(this.u('/orders/track/cancel'), { number, email });
  }
  returnAsGuest(number: string, email: string) {
    return this.http.post<TrackingDto>(this.u('/orders/track/return'), { number, email });
  }
  /** TESTING ONLY: available in the dev profile. */
  readonly testing = this.http.get<{ orderSteps: boolean }>(this.u('/testing')).pipe(shareReplay(1)); // asked once, not per order
  testAdvanceMyOrder(id: number) {
    return this.http.post<OrderDto>(this.u(`/me/orders/${id}/test-advance`), {});
  }
  testAdvanceAsGuest(number: string, email: string) {
    return this.http.post<TrackingDto>(this.u('/orders/track/test-advance'), { number, email });
  }
  updateMe(body: {
    firstName: string;
    lastName: string;
    phone: string;
    preferredShipmentMethod?: ShipmentMethod | null;
    lastParcelLockerCode?: string | null;
  }) {
    return this.http.put<UserDto>(this.u('/me'), body);
  }
  addresses() {
    return this.http.get<AddressDto[]>(this.u('/me/addresses'));
  }
  addAddress(a: AddressRequest) {
    return this.http.post<AddressDto>(this.u('/me/addresses'), a);
  }
  updateAddress(id: number, a: AddressRequest) {
    return this.http.put<AddressDto>(this.u(`/me/addresses/${id}`), a);
  }
  deleteAddress(id: number) {
    return this.http.delete<void>(this.u(`/me/addresses/${id}`));
  }
  myOrders() {
    return this.http.get<OrderDto[]>(this.u('/me/orders'));
  }
  cancelMyOrder(id: number) {
    return this.http.post<OrderDto>(this.u(`/me/orders/${id}/cancel`), {});
  }
  returnMyOrder(id: number) {
    return this.http.post<OrderDto>(this.u(`/me/orders/${id}/return`), {});
  }
  confirmDelivery(id: number) {
    return this.http.post<OrderDto>(this.u(`/me/orders/${id}/confirm-delivery`), {});
  }
}
