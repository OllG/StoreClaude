import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { API_BASE_URL } from './api';
import {
  AddressDto,
  AddressRequest,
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
  createOrder(req: CreateOrderRequest) {
    return this.http.post<OrderDto>(this.u('/orders'), req, { headers: { 'X-Silent': '1' } });
  }
  track(number: string, email: string) {
    return this.http.post<TrackingDto>(this.u('/orders/track'), { number, email }, { headers: { 'X-Silent': '1' } });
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
  confirmDelivery(id: number) {
    return this.http.post<OrderDto>(this.u(`/me/orders/${id}/confirm-delivery`), {});
  }
}
