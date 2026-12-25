import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AuthService } from './auth.service';
import { CartService } from './cart.service';
import { ProductDto } from './models';

const product = (over: Partial<ProductDto> = {}): ProductDto => ({
  id: 1, name: 'Lamp', description: '', imageUrl: null, categories: ['c'], regularPrice: 10, price: 8, discount: null,
  stock: 3, lowStockThreshold: 5, stockState: 'LOW', status: 'ACTIVE', ...over,
});

describe('CartService', () => {
  const configure = () =>
    TestBed.configureTestingModule({ providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    configure();
  });

  const login = (id: number) => {
    TestBed.inject(AuthService).login('a@b.c', 'x').subscribe();
    TestBed.inject(HttpTestingController).expectOne('/api/auth/login').flush({ token: 't' + id, user: { id, role: 'CUSTOMER' } });
    TestBed.tick();
  };

  it('adds the guest cart to the account at login, and is empty after logout', () => {
    const cart = TestBed.inject(CartService);
    const http = TestBed.inject(HttpTestingController);
    TestBed.tick();
    cart.add(product({ stock: 9 }), 2);
    login(7);
    expect(cart.loading()).toBe(true);
    http.expectOne('/api/me/cart').flush([
      { product: product({ stock: 9 }), quantity: 1 },
      { product: product({ id: 2, name: 'B' }), quantity: 1 },
    ]);
    expect(cart.items().map((i) => [i.productId, i.quantity])).toEqual([[1, 3], [2, 1]]);
    expect(sessionStorage.getItem('store.cart')).toBeNull();

    // changes made while a save is running go out together in the next one
    cart.setQuantity(1, 4);
    cart.setQuantity(1, 5);
    const first = http.expectOne('/api/me/cart');
    expect(first.request.body.items[0]).toEqual({ productId: 1, quantity: 3 });
    first.flush(null);
    const second = http.expectOne('/api/me/cart');
    expect(second.request.body.items[0]).toEqual({ productId: 1, quantity: 5 });
    second.flush(null);

    TestBed.inject(AuthService).logout();
    TestBed.tick();
    expect(cart.items()).toEqual([]);
    expect(sessionStorage.getItem('store.cart')).toBeNull();
    http.verify(); // the account's cart on the server is left alone
  });

  it('never saves before the account cart has arrived', () => {
    const cart = TestBed.inject(CartService);
    const http = TestBed.inject(HttpTestingController);
    login(7);
    cart.add(product(), 1);
    const load = http.expectOne('/api/me/cart');
    expect(load.request.method).toBe('GET');
    load.flush([{ product: product({ id: 2, name: 'B' }), quantity: 1 }]);
    const save = http.expectOne('/api/me/cart');
    expect(save.request.body.items).toEqual([{ productId: 2, quantity: 1 }, { productId: 1, quantity: 1 }]);
  });

  it('computes count and total and persists', () => {
    const cart = TestBed.inject(CartService);
    cart.add(product(), 2);
    cart.add(product({ id: 2, name: 'B', price: 5, stock: 9 }), 1);
    expect(cart.count()).toBe(3);
    expect(cart.total()).toBe(21);
    expect(JSON.parse(sessionStorage.getItem('store.cart')!)).toHaveLength(2);
    TestBed.resetTestingModule();
    configure();
    expect(TestBed.inject(CartService).count()).toBe(3);
  });

  it('caps quantity at stock', () => {
    const cart = TestBed.inject(CartService);
    cart.add(product(), 2);
    expect(cart.add(product(), 5)).toBe(3);
    cart.setQuantity(1, 99);
    expect(cart.quantityOf(1)).toBe(3);
  });

  it('caps quantity at the per-product limit', () => {
    const cart = TestBed.inject(CartService);
    expect(cart.add(product({ stock: 100 }), 25)).toBe(10);
    cart.setQuantity(1, 11);
    expect(cart.quantityOf(1)).toBe(10);
    cart.sync(new Map([[1, product({ stock: 4 })]]));
    expect(cart.quantityOf(1)).toBe(4);
  });

  it('keeps the row when the quantity input is cleared', () => {
    const cart = TestBed.inject(CartService);
    cart.add(product(), 2);
    cart.setQuantity(1, null);
    cart.setQuantity(1, undefined);
    expect(cart.quantityOf(1)).toBe(2);
  });

  it('ignores out-of-stock products and removes at quantity 0', () => {
    const cart = TestBed.inject(CartService);
    cart.add(product({ stock: 0, stockState: 'OUT' }), 1);
    expect(cart.count()).toBe(0);
    cart.add(product(), 1);
    cart.setQuantity(1, 0);
    expect(cart.items()).toEqual([]);
  });
});
